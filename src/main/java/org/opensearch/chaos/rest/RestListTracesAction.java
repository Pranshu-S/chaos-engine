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
import org.opensearch.chaos.state.TraceRequest;
import org.opensearch.core.rest.RestStatus;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.rest.BaseRestHandler;
import org.opensearch.rest.BytesRestResponse;
import org.opensearch.rest.RestRequest;
import org.opensearch.transport.client.node.NodeClient;

public class RestListTracesAction extends BaseRestHandler {

    private final TraceService traceService;

    public RestListTracesAction(TraceService traceService) {
        this.traceService = traceService;
    }

    @Override
    public String getName() {
        return "list_traces_action";
    }

    @Override
    public List<Route> routes() {
        return List.of(new Route(GET, "/_chaos/trace/list"));
    }

    @Override
    protected RestChannelConsumer prepareRequest(RestRequest request, NodeClient client)
            throws IOException {
        return channel -> {
            try {
                List<TraceRequest> traces = traceService.getActiveTraces();

                XContentBuilder builder = channel.newBuilder();
                builder.startObject();
                builder.field("total_traces", traces.size());

                long activeCount = traces.stream().filter(TraceRequest::isActive).count();
                long completedCount =
                        traces.stream()
                                .filter(trace -> !trace.isActive() && !trace.isExpired())
                                .count();

                builder.field("active_traces", activeCount);
                builder.field("completed_traces", completedCount);

                builder.startArray("traces");
                for (TraceRequest trace : traces) {
                    builder.startObject();
                    builder.field("request_id", trace.getRequestId());
                    builder.field("request_name", trace.getRequestName());
                    builder.field("duration_ms", trace.getDurationMs());
                    builder.field("start_time", trace.getStartTime());
                    builder.field("end_time", trace.getEndTime());
                    builder.field("expiry_time", trace.getExpiryTime());

                    if (trace.isActive()) {
                        builder.field("status", "active");
                    } else if (trace.isExpired()) {
                        builder.field("status", "expired");
                    } else {
                        builder.field("status", "completed");
                    }

                    builder.endObject();
                }
                builder.endArray();
                builder.endObject();

                channel.sendResponse(new BytesRestResponse(RestStatus.OK, builder));
            } catch (Exception e) {
                XContentBuilder builder = channel.newBuilder();
                builder.startObject();
                builder.field("error", "Failed to list traces: " + e.getMessage());
                builder.endObject();

                channel.sendResponse(
                        new BytesRestResponse(RestStatus.INTERNAL_SERVER_ERROR, builder));
            }
        };
    }
}
