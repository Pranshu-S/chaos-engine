package org.opensearch.chaos.transport;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.opensearch.action.support.ActionFilters;
import org.opensearch.action.support.clustermanager.TransportClusterManagerNodeAction;
import org.opensearch.chaos.state.ChaosMetadata;
import org.opensearch.cluster.ClusterState;
import org.opensearch.cluster.ClusterStateUpdateTask;
import org.opensearch.cluster.block.ClusterBlockException;
import org.opensearch.cluster.metadata.IndexNameExpressionResolver;
import org.opensearch.cluster.metadata.Metadata;
import org.opensearch.cluster.service.ClusterService;
import org.opensearch.common.Priority;
import org.opensearch.common.inject.Inject;
import org.opensearch.core.action.ActionListener;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.threadpool.ThreadPool;
import org.opensearch.transport.TransportService;

import java.io.IOException;

public class TransportDeleteChaosRuleAction extends TransportClusterManagerNodeAction<DeleteChaosRuleRequest, DeleteChaosRuleResponse> {

    private final ClusterService clusterService;
    private static final Logger log = LogManager.getLogger(TransportDeleteChaosRuleAction.class);

    @Inject
    public TransportDeleteChaosRuleAction(TransportService transportService, ClusterService clusterService,
                                         ThreadPool threadPool, ActionFilters actionFilters,
                                         IndexNameExpressionResolver indexNameExpressionResolver) {
        super(DeleteChaosRuleAction.NAME,
                transportService,
                clusterService,
                threadPool,
                actionFilters,
                DeleteChaosRuleRequest::new,
                indexNameExpressionResolver);
        this.clusterService = clusterService;
    }

    @Override
    protected String executor() {
        return ThreadPool.Names.SAME;
    }

    @Override
    protected DeleteChaosRuleResponse read(StreamInput in) throws IOException {
        return new DeleteChaosRuleResponse(in);
    }

    @Override
    protected void clusterManagerOperation(DeleteChaosRuleRequest request,
                                           ClusterState clusterState,
                                           ActionListener<DeleteChaosRuleResponse> listener) {
        
        ChaosMetadata currentMetadata = ChaosMetadata.get(clusterState);
//        if (currentMetadata == null || currentMetadata.getRules().stream()
//                .noneMatch(rule -> rule.getId().equals(request.getRuleId()))) {
//            listener.onResponse(new DeleteChaosRuleResponse(false, request.getRuleId()));
//            return;
//        }
        if (currentMetadata == null || currentMetadata.getRules().stream()
                .noneMatch(rule -> rule.getId().equals(request.getRuleId()))) {
            listener.onResponse(new DeleteChaosRuleResponse(true, request.getRuleId()));
            return;
        }


        log.info("Deleting chaos rule: {}", request.getRuleId());
        clusterService.submitStateUpdateTask("chaos_rule_delete",
            new ClusterStateUpdateTask(Priority.NORMAL) {
                @Override
                public ClusterState execute(ClusterState current) {
                    ChaosMetadata meta = ChaosMetadata.get(current);
                    var rule = meta.getRules().stream()
                        .filter(r -> r.getId().equals(request.getRuleId()))
                        .findFirst()
                        .orElse(null);

                    if (rule != null && rule.isActive()) {
                        return current;
                    }

                    ChaosMetadata newMetadata = meta.removeRule(request.getRuleId());
                    Metadata.Builder md = Metadata.builder(current.metadata())
                            .putCustom(ChaosMetadata.NAME, newMetadata);
                    return ClusterState.builder(current).metadata(md).build();
                }


                @Override
                public void onFailure(String source, Exception e) {
                    listener.onFailure(e);
                }

                @Override
                public void clusterStateProcessed(String source, ClusterState oldState, ClusterState newState) {
                    boolean deleted = oldState != newState;
                    listener.onResponse(new DeleteChaosRuleResponse(deleted, request.getRuleId()));
                }
            }
        );
    }

    @Override
    protected ClusterBlockException checkBlock(DeleteChaosRuleRequest request, ClusterState state) {
        return null;
    }
}