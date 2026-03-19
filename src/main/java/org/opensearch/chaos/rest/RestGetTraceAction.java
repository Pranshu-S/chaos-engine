/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.rest;

import static org.opensearch.rest.RestRequest.Method.GET;

import java.io.IOException;
import java.util.List;

import org.opensearch.chaos.service.TraceService;
import org.opensearch.chaos.trace.SvgGenerator;
import org.opensearch.chaos.trace.TraceSpan;
import org.opensearch.core.rest.RestStatus;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.rest.BaseRestHandler;
import org.opensearch.rest.BytesRestResponse;
import org.opensearch.rest.RestRequest;
import org.opensearch.transport.client.node.NodeClient;

public class RestGetTraceAction extends BaseRestHandler {

    private final TraceService traceService;

    public RestGetTraceAction(TraceService traceService) {
        this.traceService = traceService;
    }

    @Override
    public String getName() {
        return "get_trace_action";
    }

    @Override
    public List<Route> routes() {
        return List.of(
                new Route(GET, "/_chaos/trace/{request_id}"),
                new Route(GET, "/_chaos/trace/{request_id}/svg"));
    }

    @Override
    protected RestChannelConsumer prepareRequest(RestRequest request, NodeClient client)
            throws IOException {
        String requestId = request.param("request_id");
        boolean isSvg = request.path().endsWith("/svg");

        return channel -> {
            try {
                List<TraceSpan> spans = traceService.collectAllTraceData(requestId);

                if (spans.isEmpty()) {
                    XContentBuilder builder = channel.newBuilder();
                    builder.startObject();
                    builder.field("error", "No trace data found for request_id: " + requestId);
                    builder.endObject();

                    channel.sendResponse(new BytesRestResponse(RestStatus.NOT_FOUND, builder));
                    return;
                }

                if (isSvg) {
                    String svg = SvgGenerator.generateSvg(spans);
                    channel.sendResponse(
                            new BytesRestResponse(RestStatus.OK, "image/svg+xml", svg));
                } else {
                    XContentBuilder builder = channel.newBuilder();
                    builder.startObject();
                    builder.field("request_id", requestId);
                    builder.field("span_count", spans.size());
                    builder.startArray("spans");
                    for (TraceSpan span : spans) {
                        span.toXContent(builder, request);
                    }
                    builder.endArray();
                    builder.endObject();

                    channel.sendResponse(new BytesRestResponse(RestStatus.OK, builder));
                }
            } catch (Exception e) {
                XContentBuilder builder = channel.newBuilder();
                builder.startObject();
                builder.field("error", "Failed to get trace: " + e.getMessage());
                builder.endObject();

                channel.sendResponse(
                        new BytesRestResponse(RestStatus.INTERNAL_SERVER_ERROR, builder));
            }
        };
    }
}
