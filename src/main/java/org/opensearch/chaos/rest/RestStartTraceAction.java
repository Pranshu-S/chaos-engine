package org.opensearch.chaos.rest;

import org.opensearch.chaos.service.TraceService;
import org.opensearch.transport.client.node.NodeClient;
import org.opensearch.core.rest.RestStatus;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.rest.BaseRestHandler;
import org.opensearch.rest.BytesRestResponse;
import org.opensearch.rest.RestRequest;

import java.io.IOException;
import java.util.List;

import static org.opensearch.rest.RestRequest.Method.POST;

public class RestStartTraceAction extends BaseRestHandler {
    
    private final TraceService traceService;
    
    public RestStartTraceAction(TraceService traceService) {
        this.traceService = traceService;
    }
    
    @Override
    public String getName() {
        return "start_trace_action";
    }
    
    @Override
    public List<Route> routes() {
        return List.of(new Route(POST, "/_chaos/trace/start"));
    }
    
    @Override
    protected RestChannelConsumer prepareRequest(RestRequest request, NodeClient client) throws IOException {
        String requestName = request.param("name", "trace-" + System.currentTimeMillis());
        long durationMs = request.paramAsLong("duration_ms", 30000);
        
        return channel -> {
            try {
                String requestId = traceService.startTrace(requestName, durationMs);
                
                XContentBuilder builder = channel.newBuilder();
                builder.startObject();
                builder.field("request_id", requestId);
                builder.field("request_name", requestName);
                builder.field("duration_ms", durationMs);
                builder.field("status", "started");
                builder.endObject();
                
                channel.sendResponse(new BytesRestResponse(RestStatus.OK, builder));
            } catch (IllegalStateException e) {
                XContentBuilder builder = channel.newBuilder();
                builder.startObject();
                builder.field("error", e.getMessage());
                builder.endObject();
                
                channel.sendResponse(new BytesRestResponse(RestStatus.CONFLICT, builder));
            } catch (Exception e) {
                XContentBuilder builder = channel.newBuilder();
                builder.startObject();
                builder.field("error", "Failed to start trace: " + e.getMessage());
                builder.endObject();
                
                channel.sendResponse(new BytesRestResponse(RestStatus.INTERNAL_SERVER_ERROR, builder));
            }
        };
    }
}