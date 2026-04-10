/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.opensearch.chaos.state.TraceMetadata;
import org.opensearch.chaos.state.TraceRequest;
import org.opensearch.chaos.trace.TraceSpan;
import org.opensearch.cluster.ClusterChangedEvent;
import org.opensearch.cluster.ClusterState;
import org.opensearch.cluster.ClusterStateListener;
import org.opensearch.cluster.metadata.Metadata;
import org.opensearch.cluster.node.DiscoveryNode;
import org.opensearch.cluster.service.ClusterService;
import org.opensearch.common.inject.Inject;
import org.opensearch.common.unit.TimeValue;
import org.opensearch.threadpool.Scheduler;
import org.opensearch.threadpool.ThreadPool;
import org.opensearch.transport.client.Client;

public class TraceService implements ClusterStateListener {

    private static final Logger log = LogManager.getLogger(TraceService.class);

    private final ClusterService clusterService;
    private final Client client;
    private final AtomicReference<List<TraceRequest>> activeTraces =
            new AtomicReference<>(List.of());
    private final Map<String, List<TraceSpan>> traceData = new ConcurrentHashMap<>();
    private final Scheduler.Cancellable cleanupTask;

    @Inject
    public TraceService(ClusterService clusterService, Client client, ThreadPool threadPool) {
        this.clusterService = clusterService;
        this.client = client;

        clusterService.addListener(this);

        this.cleanupTask =
                threadPool.scheduleWithFixedDelay(
                        this::checkTraceLifecycle,
                        TimeValue.timeValueSeconds(30),
                        ThreadPool.Names.GENERIC);

        log.info("TraceService started");
    }

    public void close() {
        if (cleanupTask != null) {
            cleanupTask.cancel();
        }
    }

    public String startTrace(String requestName, long durationMs) {
        List<TraceRequest> current = activeTraces.get();
        boolean hasActive = current.stream().anyMatch(TraceRequest::isActive);

        if (hasActive) {
            throw new IllegalStateException("A trace is already active");
        }

        TraceRequest newTrace = new TraceRequest(requestName, durationMs);
        log.info("Starting trace: {} for {}ms", newTrace.getRequestId(), durationMs);

        updateTraceMetadata(newTrace);
        return newTrace.getRequestId();
    }

    public List<TraceRequest> getActiveTraces() {
        return activeTraces.get();
    }

    public boolean hasActiveTrace() {
        return activeTraces.get().stream().anyMatch(TraceRequest::isActive);
    }

    public void recordTrace(
            String action,
            DiscoveryNode targetNode,
            long startMs,
            long durationMs,
            boolean success,
            String error) {
        List<TraceRequest> current = activeTraces.get();
        for (TraceRequest trace : current) {
            if (trace.isActive()) {
                DiscoveryNode localNode = clusterService.localNode();
                TraceSpan span =
                        new TraceSpan(
                                startMs,
                                durationMs,
                                action,
                                localNode.getId(),
                                localNode.getName(),
                                targetNode.getId(),
                                targetNode.getName(),
                                success,
                                error);

                traceData.computeIfAbsent(trace.getRequestId(), k -> new ArrayList<>()).add(span);
                break;
            }
        }
    }

    public List<TraceSpan> getTraceData(String requestId) {
        return traceData.getOrDefault(requestId, List.of());
    }

    public List<TraceSpan> collectAllTraceData(String requestId) {
        return getTraceData(requestId);
    }

    private void updateTraceMetadata(TraceRequest newTrace) {
        clusterService.submitStateUpdateTask(
                "add-trace-request",
                new org.opensearch.cluster.ClusterStateUpdateTask() {
                    @Override
                    public ClusterState execute(ClusterState currentState) {
                        TraceMetadata current = TraceMetadata.get(currentState);
                        List<TraceRequest> requests =
                                current != null
                                        ? new ArrayList<>(current.getTraceRequests())
                                        : new ArrayList<>();

                        boolean hasActive = requests.stream().anyMatch(TraceRequest::isActive);
                        if (hasActive) {
                            throw new IllegalStateException(
                                    "Cannot start trace - another trace is already active in"
                                            + " cluster state");
                        }

                        requests.add(newTrace);
                        TraceMetadata newMetadata = new TraceMetadata(requests);
                        return ClusterState.builder(currentState)
                                .metadata(
                                        Metadata.builder(currentState.metadata())
                                                .putCustom(TraceMetadata.NAME, newMetadata))
                                .build();
                    }

                    @Override
                    public void onFailure(String source, Exception e) {
                        log.error("Failed to add trace request", e);
                    }
                });
    }

    private void checkTraceLifecycle() {
        try {
            ClusterState state = clusterService.state();
            TraceMetadata meta = TraceMetadata.get(state);
            if (meta == null || meta.getTraceRequests().isEmpty()) {
                return;
            }

            List<TraceRequest> expired =
                    meta.getTraceRequests().stream().filter(TraceRequest::isExpired).toList();

            if (!expired.isEmpty()) {
                log.info("Cleaning up {} expired trace requests", expired.size());
                for (TraceRequest expiredTrace : expired) {
                    traceData.remove(expiredTrace.getRequestId());
                }
                removeExpiredTraces(expired);
            }
        } catch (Exception e) {
            log.error("Error during trace lifecycle check", e);
        }
    }

    private void removeExpiredTraces(List<TraceRequest> expiredTraces) {
        clusterService.submitStateUpdateTask(
                "cleanup-expired-traces",
                new org.opensearch.cluster.ClusterStateUpdateTask() {
                    @Override
                    public ClusterState execute(ClusterState currentState) {
                        TraceMetadata current = TraceMetadata.get(currentState);
                        if (current == null) return currentState;

                        List<TraceRequest> remaining =
                                current.getTraceRequests().stream()
                                        .filter(trace -> !expiredTraces.contains(trace))
                                        .toList();

                        TraceMetadata newMetadata = new TraceMetadata(remaining);
                        return ClusterState.builder(currentState)
                                .metadata(
                                        Metadata.builder(currentState.metadata())
                                                .putCustom(TraceMetadata.NAME, newMetadata))
                                .build();
                    }

                    @Override
                    public void onFailure(String source, Exception e) {
                        log.error("Failed to cleanup expired traces", e);
                    }
                });
    }

    @Override
    public void clusterChanged(ClusterChangedEvent event) {
        updateFromState(event.state());
    }

    private void updateFromState(ClusterState state) {
        TraceMetadata meta = TraceMetadata.get(state);
        if (meta == null) {
            activeTraces.set(List.of());
            return;
        }

        List<TraceRequest> traces = meta.getTraceRequests();
        activeTraces.set(traces);

        long activeCount = traces.stream().filter(TraceRequest::isActive).count();
        log.debug("Updated traces: {} total, {} active", traces.size(), activeCount);
    }
}
