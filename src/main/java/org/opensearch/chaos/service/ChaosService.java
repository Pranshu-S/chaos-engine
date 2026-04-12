/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.service;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.opensearch.chaos.state.ChaosMetadata;
import org.opensearch.chaos.state.ChaosRule;
import org.opensearch.chaos.state.InterceptLayer;
import org.opensearch.chaos.transport.DeleteChaosRuleAction;
import org.opensearch.chaos.transport.DeleteChaosRuleRequest;
import org.opensearch.cluster.ClusterChangedEvent;
import org.opensearch.cluster.ClusterState;
import org.opensearch.cluster.ClusterStateListener;
import org.opensearch.cluster.service.ClusterService;
import org.opensearch.common.inject.Inject;
import org.opensearch.common.unit.TimeValue;
import org.opensearch.threadpool.Scheduler;
import org.opensearch.threadpool.ThreadPool;
import org.opensearch.transport.client.Client;

public class ChaosService implements ClusterStateListener {

    private static final Logger log = LogManager.getLogger(ChaosService.class);
    private final AtomicReference<List<ChaosRule>> activeRules = new AtomicReference<>(List.of());
    private final AtomicBoolean forceDisabled = new AtomicBoolean(false);
    private final ClusterService clusterService;
    private final Client client;
    private final Scheduler.Cancellable expiryTask;

    public List<ChaosRule> getActiveRules() {
        if (forceDisabled.get()) {
            return List.of();
        }
        return activeRules.get();
    }

    public List<ChaosRule> getActiveRulesForLayer(InterceptLayer layer) {
        return getActiveRules().stream()
                .filter(rule -> rule.getTarget() == layer || rule.getTarget() == InterceptLayer.ALL)
                .toList();
    }

    public void forceStopAll() {
        log.warn("Force stopping all chaos experiments on this node");
        forceDisabled.set(true);
    }

    public void enableChaos() {
        log.info("Re-enabling chaos experiments on this node");
        forceDisabled.set(false);
    }

    @Inject
    public ChaosService(ClusterService clusterService, Client client, ThreadPool threadPool) {
        this.clusterService = clusterService;
        this.client = client;

        clusterService.addListener(this);

        // Start expiry checker
        this.expiryTask =
                threadPool.scheduleWithFixedDelay(
                        this::checkExpiredRules,
                        TimeValue.timeValueSeconds(5),
                        ThreadPool.Names.GENERIC);

        log.info("Chaos Plugin started Successfully");
    }

    public void close() {
        if (expiryTask != null) {
            expiryTask.cancel();
        }
    }

    private void checkExpiredRules() {
        try {
            ClusterState state = clusterService.state();
            ChaosMetadata meta = ChaosMetadata.get(state);
            if (meta == null || meta.getRules().isEmpty()) {
                return;
            }

            for (ChaosRule rule : meta.getRules()) {
                if (System.currentTimeMillis() > rule.getEndTimestamp()) {
                    log.info("Deleting expired chaos rule: {}", rule.getId());
                    client.execute(
                            DeleteChaosRuleAction.INSTANCE,
                            new DeleteChaosRuleRequest(rule.getId()));
                }
            }
        } catch (Exception e) {
            log.error("Error checking expired chaos rules", e);
        }
    }

    @Override
    public void clusterChanged(ClusterChangedEvent event) {
        updateFromState(event.state());
    }

    private void updateFromState(ClusterState state) {
        var meta = ChaosMetadata.get(state);
        if (meta == null || meta.getRules() == null) {
            log.info("No Chaos rules set");
            activeRules.set(List.of());
            return;
        }

        List<ChaosRule> permittedRules = meta.getRules().stream().toList();

        activeRules.set(permittedRules);
        log.info("Chaos Plugin applied {} active rules", permittedRules.size());
    }
}
