package org.opensearch.chaos.plugin.rest;

import org.opensearch.client.node.NodeClient;
import org.opensearch.core.xcontent.ToXContent;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.rest.BaseRestHandler;
import org.opensearch.rest.RestRequest;
import org.opensearch.chaos.plugin.state.ChaosMetadata;
import org.opensearch.core.rest.RestStatus;


import java.io.IOException;
import java.util.List;

public class RestListChaosRulesAction extends BaseRestHandler {
    @Override public String getName() { return "chaos_list_rules"; }
    @Override public List<Route> routes() {
        return List.of(
                new Route(RestRequest.Method.GET, "/_chaos/rules"),
                new Route(RestRequest.Method.GET, "/_chaos/rules/{id}")
        );
    }

    @Override
    protected RestChannelConsumer prepareRequest(RestRequest request, NodeClient client) {
        final String id = request.param("id");
        return channel -> {
            var state = client.admin().cluster().prepareState().clear().setMetadata(true).get().getState();
            var meta = ChaosMetadata.get(state);
            XContentBuilder b = channel.newBuilder();
            b.startObject();
            b.field("rules");
            b.startArray();
            if (meta != null) {
                for (var r : meta.rules()) {
                    if (id == null || id.equals(r.id)) r.toXContent(b, ToXContent.EMPTY_PARAMS);
                }
            }
            b.endArray();
            b.endObject();
            channel.sendResponse(new org.opensearch.rest.BytesRestResponse(RestStatus.OK, b));
        };
    }
}
