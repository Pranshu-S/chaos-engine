package org.opensearch.chaos.plugin.transport;

import org.opensearch.action.support.ActionFilters;
import org.opensearch.action.support.clustermanager.TransportClusterManagerNodeAction;
import org.opensearch.chaos.plugin.state.ChaosMetadata;
import org.opensearch.chaos.plugin.state.ChaosRule;
import org.opensearch.cluster.ClusterState;
import org.opensearch.cluster.ClusterStateUpdateTask;
import org.opensearch.cluster.block.ClusterBlockException;
import org.opensearch.cluster.metadata.Metadata;
import org.opensearch.cluster.service.ClusterService;
import org.opensearch.common.Priority;
import org.opensearch.common.inject.Inject;
import org.opensearch.core.action.ActionListener;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.Writeable;
import org.opensearch.cluster.metadata.IndexNameExpressionResolver;
import org.opensearch.threadpool.ThreadPool;
import org.opensearch.transport.TransportService;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class TransportStartChaosRuleAction extends TransportClusterManagerNodeAction<
        StartChaosRuleRequest, StartChaosRuleResponse> {

    private final ClusterService clusterService;

    @Inject
    public TransportStartChaosRuleAction(
            TransportService transportService,
            ClusterService clusterService,
            ThreadPool threadPool,
            ActionFilters actionFilters,
            IndexNameExpressionResolver indexNameExpressionResolver) {
        super(StartChaosRuleAction.NAME, transportService, clusterService, threadPool, actionFilters,
                (Writeable.Reader<StartChaosRuleRequest>) StartChaosRuleRequest::new,
                indexNameExpressionResolver);
        this.clusterService = clusterService;
    }

    @Override
    protected StartChaosRuleResponse read(StreamInput in) throws IOException {
        return new StartChaosRuleResponse(in);
    }

    @Override
    protected String executor() { return ThreadPool.Names.SAME; }

    @Override
    protected ClusterBlockException checkBlock(StartChaosRuleRequest request, ClusterState state) { return null; }

    @Override
    protected void clusterManagerOperation(StartChaosRuleRequest request, ClusterState state,
                                           ActionListener<StartChaosRuleResponse> listener) {

        final long now = System.currentTimeMillis();
        final long expiresAt = now + request.getDurationMs();

        // Build effect (latency MVP)
        ChaosRule.LatencyEffect le = new ChaosRule.LatencyEffect(request.getDelayMs(), null, null);
        ChaosRule.Effect effect = new ChaosRule.Effect(ChaosRule.EffectType.LATENCY, le);

        // Build selector
        ChaosRule.NodeSel nodes = null;
        if (request.getNodeIds()!=null || request.getNodeNames()!=null || request.getNodeRoles()!=null || request.getNodeAttrs()!=null) {
            nodes = new ChaosRule.NodeSel(request.getNodeIds(), request.getNodeNames(), request.getNodeRoles(), request.getNodeAttrs());
        }
        ChaosRule.ActionSel actions = (request.getActionGlobs()!=null) ? new ChaosRule.ActionSel(request.getActionGlobs()) : null;
        ChaosRule.Selector selector = (request.getDirection()!=null || nodes!=null || actions!=null)
                ? new ChaosRule.Selector(request.getDirection(), nodes, actions)
                : null;

        // Idempotent id
        final String id = ChaosRule.computeId(effect, selector);

        clusterService.submitStateUpdateTask("chaos_rules_upsert", new ClusterStateUpdateTask(Priority.NORMAL) {
            @Override
            public ClusterState execute(ClusterState current) {
                ChaosMetadata meta = ChaosMetadata.get(current);
                List<ChaosRule> rules = new ArrayList<>(meta == null ? List.<ChaosRule>of() : meta.rules());

                // upsert by id
                boolean replaced = false;
                for (int i=0;i<rules.size();i++) {
                    ChaosRule r = rules.get(i);
                    if (Objects.equals(r.id, id)) {
                        ChaosRule updated = new ChaosRule(
                                r.id,
                                r.createdAt,
                                r.createdBy,
                                Math.max(r.expiresAt, expiresAt),
                                ChaosRule.Status.ENABLED,
                                effect,
                                selector
                        );
                        rules.set(i, updated);
                        replaced = true;
                        break;
                    }
                }
                if (!replaced) {
                    ChaosRule newRule = new ChaosRule(
                            id, now, request.getCreatedBy(), expiresAt,
                            ChaosRule.Status.ENABLED, effect, selector);
                    rules.add(newRule);
                }

                Metadata.Builder md = Metadata.builder(current.metadata()).putCustom(ChaosMetadata.NAME, new ChaosMetadata(rules));
                return ClusterState.builder(current).metadata(md).build();
            }

            @Override
            public void onFailure(String source, Exception e) {
                listener.onFailure(e);
            }

            @Override
            public void clusterStateProcessed(String source, ClusterState oldState, ClusterState newState) {
                listener.onResponse(new StartChaosRuleResponse(id, expiresAt));
            }
        });
    }
}
