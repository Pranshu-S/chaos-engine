/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.rest;

import java.io.IOException;
import java.util.List;

import org.opensearch.chaos.state.ChaosMetadata;
import org.opensearch.core.rest.RestStatus;
import org.opensearch.core.xcontent.ToXContent;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.rest.BaseRestHandler;
import org.opensearch.rest.BytesRestResponse;
import org.opensearch.rest.RestRequest;
import org.opensearch.transport.client.node.NodeClient;

public class RestListChaosRulesAction extends BaseRestHandler {

    @Override
    public String getName() {
        return "chaos_list_rules";
    }

    @Override
    public List<Route> routes() {
        return List.of(
                new Route(RestRequest.Method.GET, "/_chaos/rules"),
                new Route(RestRequest.Method.GET, "/_chaos/rules/{rule_id}"));
    }

    @Override
    protected RestChannelConsumer prepareRequest(RestRequest restRequest, NodeClient nodeClient)
            throws IOException {
        final String id = restRequest.param("rule_id");
        return channel -> {
            var state =
                    nodeClient
                            .admin()
                            .cluster()
                            .prepareState()
                            .clear()
                            .setMetadata(true)
                            .get()
                            .getState();
            var meta = ChaosMetadata.get(state);
            XContentBuilder b = channel.newBuilder();
            b.startObject();
            b.field("rules");
            b.startArray();
            if (meta != null) {
                for (var r : meta.getRules()) {
                    if (id == null || id.equals(r.getId()))
                        r.toXContent(b, ToXContent.EMPTY_PARAMS);
                }
            }
            b.endArray();
            b.endObject();
            channel.sendResponse(new BytesRestResponse(RestStatus.OK, b));
        };
    }
}
