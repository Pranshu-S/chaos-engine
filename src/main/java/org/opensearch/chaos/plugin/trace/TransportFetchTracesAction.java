// src/main/java/org/opensearch/chaos/plugin/trace/TransportFetchTracesAction.java
package org.opensearch.chaos.plugin.trace;

import org.opensearch.action.FailedNodeException;
import org.opensearch.action.support.ActionFilters;
import org.opensearch.action.support.nodes.TransportNodesAction;
import org.opensearch.cluster.ClusterName;
import org.opensearch.cluster.node.DiscoveryNode;
import org.opensearch.cluster.service.ClusterService;
import org.opensearch.common.inject.Inject;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.Writeable;
import org.opensearch.threadpool.ThreadPool;
import org.opensearch.transport.TransportService;

import java.io.IOException;
import java.util.List;

public class TransportFetchTracesAction extends TransportNodesAction<
        FetchTracesRequest,
        FetchTracesNodesResponse,
        FetchTracesNodeRequest,
        FetchTracesNodeResponse> {

    private final ClusterService clusterService;
    private final TracingService tracing;

    @Inject
    public TransportFetchTracesAction(
            ThreadPool threadPool,
            ClusterService clusterService,
            TransportService transportService,
            ActionFilters actionFilters,
            TracingService tracing) {

        super(FetchTracesAction.NAME,
                threadPool,
                clusterService,
                transportService,
                actionFilters,
                (Writeable.Reader<FetchTracesRequest>) FetchTracesRequest::new,         // top-level request
                (Writeable.Reader<FetchTracesNodeRequest>) FetchTracesNodeRequest::new, // per-node request
                ThreadPool.Names.GENERIC,
                FetchTracesNodeResponse.class);

        this.clusterService = clusterService;
        this.tracing = tracing;
    }

    @Override
    protected FetchTracesNodesResponse newResponse(FetchTracesRequest request,
                                                   List<FetchTracesNodeResponse> responses,
                                                   List<FailedNodeException> failures) {
        return new FetchTracesNodesResponse(clusterService.getClusterName(), responses, failures);
    }

    @Override
    protected FetchTracesNodeRequest newNodeRequest(FetchTracesRequest request) {
        long since = System.currentTimeMillis() - Math.max(1, request.windowMs);
        return new FetchTracesNodeRequest(since, Math.max(1, request.limit),
                request.actionGlob, request.direction, request.nodeFilter);
    }

    @Override
    protected FetchTracesNodeResponse newNodeResponse(StreamInput in) throws IOException {
        return new FetchTracesNodeResponse(in);
    }

    @Override
    protected FetchTracesNodeResponse nodeOperation(FetchTracesNodeRequest req) {
        List<TraceSpan> spans = tracing.snapshot(req.sinceMs, req.actionGlob, req.direction, req.nodeFilter, req.limit);
        DiscoveryNode node = clusterService.localNode();
        return new FetchTracesNodeResponse(node, spans);
    }
}
