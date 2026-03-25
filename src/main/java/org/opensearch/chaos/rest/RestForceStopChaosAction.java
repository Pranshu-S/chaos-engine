/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.rest;

import static org.opensearch.rest.RestRequest.Method.POST;

import java.io.IOException;
import java.util.List;

import org.opensearch.chaos.service.ChaosService;
import org.opensearch.core.rest.RestStatus;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.rest.BaseRestHandler;
import org.opensearch.rest.BytesRestResponse;
import org.opensearch.rest.RestRequest;
import org.opensearch.transport.client.node.NodeClient;

public class RestForceStopChaosAction extends BaseRestHandler {

    private final ChaosService chaosService;

    public RestForceStopChaosAction(ChaosService chaosService) {
        this.chaosService = chaosService;
    }

    @Override
    public String getName() {
        return "force_stop_chaos_action";
    }

    @Override
    public List<Route> routes() {
        return List.of(new Route(POST, "/_chaos/force_stop"));
    }

    @Override
    protected RestChannelConsumer prepareRequest(RestRequest request, NodeClient client)
            throws IOException {
        return channel -> {
            chaosService.forceStopAll();

            XContentBuilder builder = channel.newBuilder();
            builder.startObject();
            builder.field("acknowledged", true);
            builder.field("message", "All chaos experiments force stopped on local node");
            builder.endObject();

            channel.sendResponse(new BytesRestResponse(RestStatus.OK, builder));
        };
    }
}
