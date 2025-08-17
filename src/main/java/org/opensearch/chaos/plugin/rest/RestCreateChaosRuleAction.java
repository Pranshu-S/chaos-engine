package org.opensearch.chaos.plugin.rest;

import org.opensearch.client.node.NodeClient;
import org.opensearch.core.xcontent.XContentParser;
import org.opensearch.rest.BaseRestHandler;
import org.opensearch.rest.RestRequest;
import org.opensearch.rest.action.RestToXContentListener;
import org.opensearch.chaos.plugin.transport.*;

import java.io.IOException;
import java.util.List;
import java.util.Map;

public class RestCreateChaosRuleAction extends BaseRestHandler {
    @Override public String getName() { return "chaos_create_rule"; }
    @Override public List<Route> routes() {
        return List.of(new Route(RestRequest.Method.POST, "/_chaos/rules"));
    }

    @Override
    protected RestChannelConsumer prepareRequest(RestRequest request, NodeClient client) throws IOException {
        // Parse payload
        long durationMs = -1, delayMs = -1;
        String effectType = null, direction = null, createdBy = "rest";
        List<String> ids=null, names=null, roles=null, actionGlobs=null; Map<String,String> attrs=null;

        try (XContentParser p = request.contentParser()) {
            if (p.nextToken() != XContentParser.Token.START_OBJECT) throw new IllegalArgumentException("expected START_OBJECT");
            while (p.nextToken() != XContentParser.Token.END_OBJECT) {
                String f = p.currentName(); p.nextToken();
                switch (f) {
                    case "duration_ms" -> durationMs = p.longValue();
                    case "effect" -> {
                        if (p.currentToken() != XContentParser.Token.START_OBJECT) throw new IllegalArgumentException("effect must be object");
                        while (p.nextToken() != XContentParser.Token.END_OBJECT) {
                            String ef = p.currentName(); p.nextToken();
                            switch (ef) {
                                case "type"     -> effectType = p.text();
                                case "delay_ms" -> delayMs = p.longValue(); // for latency
                                default -> p.skipChildren();
                            }
                        }
                    }
                    case "selector" -> {
                        if (p.currentToken() != XContentParser.Token.START_OBJECT) throw new IllegalArgumentException("selector must be object");
                        while (p.nextToken() != XContentParser.Token.END_OBJECT) {
                            String sf = p.currentName(); p.nextToken();
                            switch (sf) {
                                case "direction" -> direction = p.text();
                                case "nodes" -> {
                                    if (p.currentToken() != XContentParser.Token.START_OBJECT) throw new IllegalArgumentException("nodes must be object");
                                    while (p.nextToken() != XContentParser.Token.END_OBJECT) {
                                        String nf = p.currentName(); p.nextToken();
                                        switch (nf) {
                                            case "ids" -> { ids = readStringArray(p); }
                                            case "names" -> { names = readStringArray(p); }
                                            case "roles" -> { roles = readStringArray(p); }
                                            case "attributes" -> { attrs = readStringMap(p); }
                                            default -> p.skipChildren();
                                        }
                                    }
                                }
                                case "actions" -> {
                                    if (p.currentToken() != XContentParser.Token.START_OBJECT) throw new IllegalArgumentException("actions must be object");
                                    while (p.nextToken() != XContentParser.Token.END_OBJECT) {
                                        String af = p.currentName(); p.nextToken();
                                        if ("allow_globs".equals(af)) actionGlobs = readStringArray(p); else p.skipChildren();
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

        if (durationMs <= 0) throw new IllegalArgumentException("duration_ms > 0 required");
        if (!"latency".equalsIgnoreCase(effectType)) throw new IllegalArgumentException("effect.type must be 'latency' (MVP)");
        if (delayMs < 0) throw new IllegalArgumentException("effect.delay_ms must be >= 0");

        StartChaosRuleRequest req = StartChaosRuleRequest.latency(delayMs, durationMs, direction, ids, names, roles, attrs, actionGlobs, createdBy);
        return ch -> client.execute(StartChaosRuleAction.INSTANCE, req, new RestToXContentListener<>(ch));
    }

    private static java.util.List<String> readStringArray(XContentParser p) throws IOException {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (p.currentToken() == XContentParser.Token.START_ARRAY) {
            while (p.nextToken() != XContentParser.Token.END_ARRAY) out.add(p.text());
        }
        return out.isEmpty()? null : out;
    }
    private static java.util.Map<String,String> readStringMap(XContentParser p) throws IOException {
        java.util.Map<String,String> out = new java.util.HashMap<>();
        if (p.currentToken() == XContentParser.Token.START_OBJECT) {
            while (p.nextToken() != XContentParser.Token.END_OBJECT) {
                String k = p.currentName(); p.nextToken(); out.put(k, p.text());
            }
        }
        return out.isEmpty()? null : out;
    }
}
