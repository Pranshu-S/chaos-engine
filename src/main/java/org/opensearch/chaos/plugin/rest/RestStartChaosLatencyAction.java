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

import static org.opensearch.common.xcontent.support.XContentMapValues.nodeMapValue;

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

    // RestStartChaosLatencyAction.java (prepareRequest)
    @Override
    protected RestChannelConsumer prepareRequest(RestRequest request, NodeClient client) throws IOException {
        long delayMs = -1, durationMs = -1;
        String direction = null;
        java.util.List<String> ids = null, names = null, roles = null, actionGlobs = null;
        java.util.Map<String,String> attrs = null;

        try (XContentParser p = request.contentParser()) {
            if (p.nextToken() != XContentParser.Token.START_OBJECT) {
                throw new IllegalArgumentException("expected START_OBJECT");
            }
            while (p.nextToken() != XContentParser.Token.END_OBJECT) {
                final String field = p.currentName();
                p.nextToken();
                switch (field) {
                    case "delay_ms"    -> delayMs    = p.longValue();
                    case "duration_ms" -> durationMs = p.longValue();

                    case "selector" -> {
                        if (p.currentToken() != XContentParser.Token.START_OBJECT)
                            throw new IllegalArgumentException("selector must be an object");
                        while (p.nextToken() != XContentParser.Token.END_OBJECT) {
                            final String sf = p.currentName();
                            p.nextToken();
                            switch (sf) {
                                case "direction" -> direction = p.text();

                                case "nodes" -> {
                                    if (p.currentToken() != XContentParser.Token.START_OBJECT)
                                        throw new IllegalArgumentException("selector.nodes must be an object");
                                    while (p.nextToken() != XContentParser.Token.END_OBJECT) {
                                        final String nf = p.currentName();
                                        p.nextToken();
                                        switch (nf) {
                                            case "ids" -> {
                                                ids = new java.util.ArrayList<>();
                                                if (p.currentToken() == XContentParser.Token.START_ARRAY) {
                                                    while (p.nextToken() != XContentParser.Token.END_ARRAY) {
                                                        ids.add(p.text());
                                                    }
                                                }
                                            }
                                            case "names" -> {
                                                names = new java.util.ArrayList<>();
                                                if (p.currentToken() == XContentParser.Token.START_ARRAY) {
                                                    while (p.nextToken() != XContentParser.Token.END_ARRAY) {
                                                        names.add(p.text());
                                                    }
                                                }
                                            }
                                            case "roles" -> {
                                                roles = new java.util.ArrayList<>();
                                                if (p.currentToken() == XContentParser.Token.START_ARRAY) {
                                                    while (p.nextToken() != XContentParser.Token.END_ARRAY) {
                                                        roles.add(p.text());
                                                    }
                                                }
                                            }
                                            case "attributes" -> {
                                                attrs = new java.util.HashMap<>();
                                                if (p.currentToken() == XContentParser.Token.START_OBJECT) {
                                                    while (p.nextToken() != XContentParser.Token.END_OBJECT) {
                                                        String k = p.currentName(); p.nextToken();
                                                        attrs.put(k, p.text());
                                                    }
                                                }
                                            }
                                            default -> p.skipChildren();
                                        }
                                    }
                                }

                                case "actions" -> {
                                    if (p.currentToken() != XContentParser.Token.START_OBJECT)
                                        throw new IllegalArgumentException("selector.actions must be an object");
                                    while (p.nextToken() != XContentParser.Token.END_OBJECT) {
                                        final String af = p.currentName();
                                        p.nextToken();
                                        if ("allow_globs".equals(af)) {
                                            actionGlobs = new java.util.ArrayList<>();
                                            if (p.currentToken() == XContentParser.Token.START_ARRAY) {
                                                while (p.nextToken() != XContentParser.Token.END_ARRAY) {
                                                    actionGlobs.add(p.text());
                                                }
                                            }
                                        } else {
                                            p.skipChildren();
                                        }
                                    }
                                }

                                default -> p.skipChildren();
                            }
                        }
                    }

                    default -> p.skipChildren();
                }
            }
        }

        if (delayMs < 0 || durationMs <= 0)
            throw new IllegalArgumentException("delay_ms >= 0 and duration_ms > 0 required");

        StartChaosLatencyRequest req = new StartChaosLatencyRequest(delayMs, durationMs);
        req.setDirection(direction);
        req.setNodeIds(ids); req.setNodeNames(names); req.setNodeRoles(roles); req.setNodeAttrs(attrs);
        req.setActionGlobs(actionGlobs);

        return ch -> client.execute(StartChaosLatencyAction.INSTANCE, req, new RestToXContentListener<>(ch));
    }

}
