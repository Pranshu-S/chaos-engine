// src/main/java/org/opensearch/chaos/plugin/rest/RestGetTraceSpansAction.java
package org.opensearch.chaos.plugin.rest;

import org.opensearch.client.node.NodeClient;
import org.opensearch.rest.BaseRestHandler;
import org.opensearch.rest.RestRequest;
import org.opensearch.rest.RestHandler.Route;
import org.opensearch.rest.action.RestToXContentListener;
import org.opensearch.chaos.plugin.trace.*;

import java.io.IOException;
import java.util.List;

public class RestGetTraceSpansAction extends BaseRestHandler {
    @Override public String getName() { return "chaos_get_trace_spans"; }
    @Override public List<Route> routes() {
        return List.of(new Route(RestRequest.Method.GET, "/_chaos/trace/spans"));
    }
    @Override protected RestChannelConsumer prepareRequest(RestRequest req, NodeClient client) throws IOException {
        long windowMs = req.paramAsLong("window_ms", 10_000);
        int limit = req.paramAsInt("limit", 2000);
        String action = req.param("actions");
        String direction = req.param("direction");
        String node = req.param("node");

        FetchTracesRequest r = new FetchTracesRequest();
        r.windowMs = windowMs; r.limit = limit; r.actionGlob = action; r.direction = direction; r.nodeFilter = node;

        return ch -> client.execute(FetchTracesAction.INSTANCE, r, new RestToXContentListener<>(ch));
    }
}
