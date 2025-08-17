package org.opensearch.chaos.plugin.transport;

import org.opensearch.action.FailedNodeException;
import org.opensearch.action.support.ActionFilters;
import org.opensearch.action.support.nodes.TransportNodesAction;
import org.opensearch.chaos.plugin.ChaosService;
import org.opensearch.cluster.node.DiscoveryNode;
import org.opensearch.cluster.service.ClusterService;
import org.opensearch.common.inject.Inject;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.threadpool.ThreadPool;
import org.opensearch.transport.TransportService;

import java.io.IOException;
import java.util.List;

public class TransportForceStopRulesAction extends TransportNodesAction<
        ForceStopRulesRequest,
        ForceStopRulesResponse,
        ForceStopRulesNodeRequest,
        ForceStopRulesNodeResponse> {

    private final ClusterService clusterService;
    private final ChaosService chaosService;

    @Inject
    public TransportForceStopRulesAction(
            ThreadPool threadPool,
            ClusterService clusterService,
            TransportService transportService,
            ActionFilters actionFilters,
            ChaosService chaosService) {
        super(
                ForceStopRulesAction.NAME,
                threadPool,
                clusterService,
                transportService,
                actionFilters,
                ForceStopRulesRequest::new,
                ForceStopRulesNodeRequest::new,
                ThreadPool.Names.GENERIC,
                ForceStopRulesNodeResponse.class
        );
        this.clusterService = clusterService;
        this.chaosService = chaosService;
    }

    @Override
    protected ForceStopRulesResponse newResponse(ForceStopRulesRequest request,
                                                 List<ForceStopRulesNodeResponse> responses,
                                                 List<FailedNodeException> failures) {
        // IMPORTANT: include ClusterName
        return new ForceStopRulesResponse(clusterService.getClusterName(), responses, failures);
    }

    @Override
    protected ForceStopRulesNodeRequest newNodeRequest(ForceStopRulesRequest request) {
        // some code paths use this overload
        return new ForceStopRulesNodeRequest(request.ids());
    }

    @Override
    protected ForceStopRulesNodeResponse newNodeResponse(StreamInput in) throws IOException {
        return new ForceStopRulesNodeResponse(in);
    }

    @Override
    protected ForceStopRulesNodeResponse nodeOperation(ForceStopRulesNodeRequest nodeRequest) {
        if (nodeRequest.ids() != null && !nodeRequest.ids().isEmpty()) {
            chaosService.suppressRules(nodeRequest.ids());
        }
        DiscoveryNode node = clusterService.localNode();
        int count = nodeRequest.ids() == null ? 0 : nodeRequest.ids().size();
        return new ForceStopRulesNodeResponse(node, count);
    }
}
