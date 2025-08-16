package org.opensearch.chaos.plugin.rest;

import org.opensearch.client.node.NodeClient;
import org.opensearch.common.settings.Settings;
import org.opensearch.core.xcontent.MediaTypeRegistry;
import org.opensearch.core.xcontent.XContentParser;
import org.opensearch.rest.BaseRestHandler;
import org.opensearch.rest.RestController;
import org.opensearch.rest.RestHandler.Route;
import org.opensearch.rest.RestRequest;
import org.opensearch.rest.action.RestToXContentListener;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

import org.opensearch.chaos.plugin.transport.StartChaosLatencyAction;
import org.opensearch.chaos.plugin.transport.StartChaosLatencyRequest;

public class RestStartChaosLatencyAction extends BaseRestHandler {

    public RestStartChaosLatencyAction() {}

    @Override
    public String getName() {
        return "chaos_start_latency";
    }

    @Override
    public List<Route> routes() {
        return List.of(new Route(RestRequest.Method.POST, "/_chaos/latency"));
    }

    @Override
    protected RestChannelConsumer prepareRequest(RestRequest request, NodeClient client) throws IOException {
        request.contentParser().nextToken(); // move to START_OBJECT
        long delayMs = -1;
        long durationMs = -1;

        try (XContentParser parser = request.contentParser()) {
            if (parser.currentToken() == null) parser.nextToken();
            while (parser.nextToken() != XContentParser.Token.END_OBJECT) {
                String field = parser.currentName();
                parser.nextToken();
                if ("delay_ms".equals(field)) {
                    delayMs = parser.longValue();
                } else if ("duration_ms".equals(field)) {
                    durationMs = parser.longValue();
                } else {
                    parser.skipChildren();
                }
            }
        }

        if (delayMs < 0 || durationMs <= 0) {
            throw new IllegalArgumentException(String.format(Locale.ROOT,
                    "Invalid payload: delay_ms >= 0 and duration_ms > 0 required (got delay_ms=%d, duration_ms=%d)",
                    delayMs, durationMs));
        }

        StartChaosLatencyRequest req = new StartChaosLatencyRequest(delayMs, durationMs);

        return channel ->
                client.execute(StartChaosLatencyAction.INSTANCE, req, new RestToXContentListener<>(channel));
    }
}
