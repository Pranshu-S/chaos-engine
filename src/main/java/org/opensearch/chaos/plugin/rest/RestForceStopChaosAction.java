package org.opensearch.chaos.plugin.rest;

import org.opensearch.client.node.NodeClient;
import org.opensearch.core.xcontent.XContentParser;
import org.opensearch.rest.BaseRestHandler;
import org.opensearch.rest.RestRequest;
import org.opensearch.rest.action.RestToXContentListener;
import org.opensearch.chaos.plugin.transport.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class RestForceStopChaosAction extends BaseRestHandler {
    @Override public String getName() { return "chaos_force_stop"; }
    @Override public List<Route> routes() {
        return List.of(new Route(RestRequest.Method.POST, "/_chaos/force_stop"));
    }

    @Override
    protected RestChannelConsumer prepareRequest(RestRequest request, NodeClient client) throws IOException {
        List<String> ids = new ArrayList<>();
        try (XContentParser p = request.contentParser()) {
            if (p.nextToken() != XContentParser.Token.START_OBJECT) throw new IllegalArgumentException("expected START_OBJECT");
            while (p.nextToken() != XContentParser.Token.END_OBJECT) {
                String f = p.currentName(); p.nextToken();
                if ("ids".equals(f) && p.currentToken() == XContentParser.Token.START_ARRAY) {
                    while (p.nextToken() != XContentParser.Token.END_ARRAY) ids.add(p.text());
                } else p.skipChildren();
            }
        }
        ForceStopRulesRequest req = new ForceStopRulesRequest(ids);
        return ch -> client.execute(ForceStopRulesAction.INSTANCE, req, new RestToXContentListener<>(ch));
    }
}
