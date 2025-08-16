package org.opensearch.chaos.plugin.transport;

import org.opensearch.core.action.ActionListener;
import org.opensearch.action.support.ActionFilters;
import org.opensearch.action.support.clustermanager.TransportClusterManagerNodeAction;
import org.opensearch.cluster.ClusterState;
import org.opensearch.cluster.ClusterStateUpdateTask;
import org.opensearch.cluster.block.ClusterBlockException;
import org.opensearch.cluster.metadata.IndexNameExpressionResolver;
import org.opensearch.cluster.metadata.Metadata;
import org.opensearch.cluster.service.ClusterService;
import org.opensearch.common.Priority;
import org.opensearch.core.common.io.stream.StreamInput;   // keep core.* consistent
import org.opensearch.core.common.io.stream.Writeable;
import org.opensearch.threadpool.ThreadPool;
import org.opensearch.transport.TransportService;
import org.opensearch.common.inject.Inject;

import org.opensearch.chaos.plugin.state.ChaosLatencyMetadata;

import java.io.IOException;

public class TransportStartChaosLatencyAction extends TransportClusterManagerNodeAction<
        StartChaosLatencyRequest, StartChaosLatencyResponse> {

    @Inject
    public TransportStartChaosLatencyAction(
            TransportService transportService,
            ClusterService clusterService,
            ThreadPool threadPool,
            ActionFilters actionFilters,
            IndexNameExpressionResolver indexNameExpressionResolver) {

        // ctor variant WITHOUT SystemIndexAccessLevel
        super(StartChaosLatencyAction.NAME,
                transportService,
                clusterService,
                threadPool,
                actionFilters,
                (Writeable.Reader<StartChaosLatencyRequest>) StartChaosLatencyRequest::new,
                indexNameExpressionResolver);
    }

    // Make sure this matches the base class EXACTLY (core.* here)
    @Override
    protected StartChaosLatencyResponse read(final StreamInput in) throws IOException {
        return new StartChaosLatencyResponse(in);
    }

    @Override
    protected String executor() {
        return ThreadPool.Names.SAME;
    }

    @Override
    protected ClusterBlockException checkBlock(StartChaosLatencyRequest request, ClusterState state) {
        return null;
    }

    @Override
    protected void clusterManagerOperation(
            StartChaosLatencyRequest request,
            ClusterState state,
            ActionListener<StartChaosLatencyResponse> listener) {

        final long now = System.currentTimeMillis();
        final long expiresAt = now + request.getDurationMs();
        final ChaosLatencyMetadata newMeta = new ChaosLatencyMetadata(request.getDelayMs(), expiresAt);

        // Use submitStateUpdateTask on 2.17
        clusterService.submitStateUpdateTask("chaos_latency_update",
                new ClusterStateUpdateTask(Priority.NORMAL) {
                    @Override
                    public ClusterState execute(ClusterState current) {
                        Metadata.Builder md = Metadata.builder(current.metadata())
                                .putCustom(ChaosLatencyMetadata.NAME, newMeta);
                        return ClusterState.builder(current).metadata(md).build();
                    }

                    // 2.17 signature includes the source
                    @Override
                    public void onFailure(String source, Exception e) {
                        listener.onFailure(e);
                    }

                    @Override
                    public void clusterStateProcessed(String source, ClusterState oldState, ClusterState newState) {
                        listener.onResponse(new StartChaosLatencyResponse(request.getDelayMs(), expiresAt));
                    }
                });
    }
}
