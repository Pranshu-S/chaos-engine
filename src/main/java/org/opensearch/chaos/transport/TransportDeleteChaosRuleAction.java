/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.transport;

import java.io.IOException;
import java.util.Optional;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.opensearch.action.support.ActionFilters;
import org.opensearch.action.support.clustermanager.TransportClusterManagerNodeAction;
import org.opensearch.chaos.state.ChaosMetadata;
import org.opensearch.chaos.state.ChaosRule;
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

public class TransportDeleteChaosRuleAction
        extends TransportClusterManagerNodeAction<DeleteChaosRuleRequest, DeleteChaosRuleResponse> {

    private final ClusterService clusterService;
    private static final Logger log = LogManager.getLogger(TransportDeleteChaosRuleAction.class);

    @Inject
    public TransportDeleteChaosRuleAction(
            TransportService transportService,
            ClusterService clusterService,
            ThreadPool threadPool,
            ActionFilters actionFilters,
            IndexNameExpressionResolver indexNameExpressionResolver) {
        super(
                DeleteChaosRuleAction.NAME,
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
    protected void clusterManagerOperation(
            DeleteChaosRuleRequest request,
            ClusterState clusterState,
            ActionListener<DeleteChaosRuleResponse> listener) {

        ChaosMetadata currentMetadata = ChaosMetadata.get(clusterState);
        if (currentMetadata == null) {
            listener.onResponse(new DeleteChaosRuleResponse(false, request.getRuleId()));
            return;
        }

        Optional<ChaosRule> rule =
                currentMetadata.getRules().stream()
                        .filter(r -> r.getId().equals(request.getRuleId()))
                        .findFirst();

        if (rule.isEmpty()) {
            log.info("Chaos rule not found: {}", request.getRuleId());
            listener.onResponse(new DeleteChaosRuleResponse(false, request.getRuleId()));
            return;
        }

        if (rule.get().isActive()) {
            log.info("Cannot delete active chaos rule: {}", request.getRuleId());
            listener.onResponse(new DeleteChaosRuleResponse(false, request.getRuleId()));
            return;
        }

        log.info("Deleting chaos rule: {}", request.getRuleId());
        clusterService.submitStateUpdateTask(
                "chaos_rule_delete",
                new ClusterStateUpdateTask(Priority.NORMAL) {

                    @Override
                    public ClusterState execute(ClusterState current) {
                        ChaosMetadata meta = ChaosMetadata.get(current);
                        ChaosMetadata newMetadata = meta.removeRule(request.getRuleId());

                        Metadata.Builder md =
                                Metadata.builder(current.metadata())
                                        .putCustom(ChaosMetadata.NAME, newMetadata);
                        return ClusterState.builder(current).metadata(md).build();
                    }

                    @Override
                    public void onFailure(String source, Exception e) {
                        listener.onFailure(e);
                    }

                    @Override
                    public void clusterStateProcessed(
                            String source, ClusterState oldState, ClusterState newState) {
                        listener.onResponse(new DeleteChaosRuleResponse(true, request.getRuleId()));
                    }
                });
    }

    @Override
    protected ClusterBlockException checkBlock(DeleteChaosRuleRequest request, ClusterState state) {
        return null;
    }
}
