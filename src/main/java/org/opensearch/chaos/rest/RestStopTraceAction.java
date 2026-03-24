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

import org.opensearch.chaos.service.TraceService;
import org.opensearch.chaos.state.TraceRequest;
import org.opensearch.core.rest.RestStatus;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.rest.BaseRestHandler;
import org.opensearch.rest.BytesRestResponse;
import org.opensearch.rest.RestRequest;
import org.opensearch.transport.client.node.NodeClient;

public class RestStopTraceAction extends BaseRestHandler {

    private final TraceService traceService;

    public RestStopTraceAction(TraceService traceService) {
        this.traceService = traceService;
    }

    @Override
    public String getName() {
        return "stop_trace_action";
    }

    @Override
    public List<Route> routes() {
        return List.of(new Route(POST, "/_chaos/trace/stop"));
    }

    @Override
    protected RestChannelConsumer prepareRequest(RestRequest request, NodeClient client)
            throws IOException {
        return channel -> {
            try {
                List<TraceRequest> traces = traceService.getActiveTraces();
                List<TraceRequest> activeTraces =
                        traces.stream().filter(TraceRequest::isActive).toList();

                if (activeTraces.isEmpty()) {
                    XContentBuilder builder = channel.newBuilder();
                    builder.startObject();
                    builder.field("message", "No active traces to stop");
                    builder.field("active_traces", 0);
                    builder.endObject();

                    channel.sendResponse(new BytesRestResponse(RestStatus.OK, builder));
                    return;
                }

                // Note: Traces will automatically stop when their duration expires
                // This endpoint just provides information about active traces
                XContentBuilder builder = channel.newBuilder();
                builder.startObject();
                builder.field(
                        "message", "Active traces will stop automatically when duration expires");
                builder.field("active_traces", activeTraces.size());
                builder.startArray("traces");
                for (TraceRequest trace : activeTraces) {
                    builder.startObject();
                    builder.field("request_id", trace.getRequestId());
                    builder.field("request_name", trace.getRequestName());
                    builder.field(
                            "remaining_ms",
                            Math.max(0, trace.getEndTime() - System.currentTimeMillis()));
                    builder.endObject();
                }
                builder.endArray();
                builder.endObject();

                channel.sendResponse(new BytesRestResponse(RestStatus.OK, builder));
            } catch (Exception e) {
                XContentBuilder builder = channel.newBuilder();
                builder.startObject();
                builder.field("error", "Failed to stop trace: " + e.getMessage());
                builder.endObject();

                channel.sendResponse(
                        new BytesRestResponse(RestStatus.INTERNAL_SERVER_ERROR, builder));
            }
        };
    }
}
