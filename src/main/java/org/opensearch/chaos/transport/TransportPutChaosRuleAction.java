/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.transport;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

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

public class TransportPutChaosRuleAction
        extends TransportClusterManagerNodeAction<PutChaosRuleRequest, PutChaosRuleResponse> {

    private final ClusterService clusterService;
    private static final Logger log = LogManager.getLogger(TransportPutChaosRuleAction.class);

    @Inject
    public TransportPutChaosRuleAction(
            TransportService transportService,
            ClusterService clusterService,
            ThreadPool threadPool,
            ActionFilters actionFilters,
            IndexNameExpressionResolver indexNameExpressionResolver) {
        super(
                PutChaosRuleAction.NAME,
                transportService,
                clusterService,
                threadPool,
                actionFilters,
                PutChaosRuleRequest::new,
                indexNameExpressionResolver);
        this.clusterService = clusterService;
    }

    @Override
    protected String executor() {
        return ThreadPool.Names.SAME;
    }

    @Override
    protected PutChaosRuleResponse read(StreamInput in) throws IOException {
        return new PutChaosRuleResponse(in);
    }

    @Override
    protected void clusterManagerOperation(
            PutChaosRuleRequest request,
            ClusterState clusterState,
            ActionListener<PutChaosRuleResponse> listener) {
        ChaosRule chaosRule = ChaosRule.fromRequest(request);
        log.info("CHAOS chaosRule - {}", chaosRule);
        clusterService.submitStateUpdateTask(
                "chaos_rules_upsert",
                new ClusterStateUpdateTask(Priority.NORMAL) {

                    @Override
                    public ClusterState execute(ClusterState current) {
                        ChaosMetadata meta = ChaosMetadata.get(current);
                        List<ChaosRule> rules =
                                new ArrayList<>(meta == null ? List.of() : meta.getRules());
                        rules.add(chaosRule);

                        Metadata.Builder md =
                                Metadata.builder(current.metadata())
                                        .putCustom(ChaosMetadata.NAME, new ChaosMetadata(rules));
                        return ClusterState.builder(current).metadata(md).build();
                    }

                    @Override
                    public void onFailure(String source, Exception e) {
                        listener.onFailure(e);
                    }

                    @Override
                    public void clusterStateProcessed(
                            String source, ClusterState oldState, ClusterState newState) {
                        listener.onResponse(
                                new PutChaosRuleResponse(
                                        chaosRule.getId(), chaosRule.getEndTimestamp()));
                    }
                });
    }

    @Override
    protected ClusterBlockException checkBlock(PutChaosRuleRequest request, ClusterState state) {
        return null;
    }
}
