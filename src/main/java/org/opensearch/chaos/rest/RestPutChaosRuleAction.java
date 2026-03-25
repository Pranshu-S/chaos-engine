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

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.opensearch.chaos.transport.PutChaosRuleAction;
import org.opensearch.chaos.transport.PutChaosRuleRequest;
import org.opensearch.core.xcontent.XContentParser;
import org.opensearch.core.xcontent.XContentParserUtils;
import org.opensearch.rest.BaseRestHandler;
import org.opensearch.rest.RestRequest;
import org.opensearch.rest.action.RestToXContentListener;
import org.opensearch.transport.client.node.NodeClient;

public class RestPutChaosRuleAction extends BaseRestHandler {
    private static final Logger log = LogManager.getLogger(RestPutChaosRuleAction.class);

    @Override
    public String getName() {
        return "chaos_create_rule";
    }

    @Override
    public List<Route> routes() {
        return List.of(new Route(RestRequest.Method.POST, "/_chaos/rules"));
    }

    @Override
    protected RestChannelConsumer prepareRequest(RestRequest restRequest, NodeClient nodeClient)
            throws IOException {
        try (XContentParser p = restRequest.contentParser()) {
            if (p.nextToken() != XContentParser.Token.START_OBJECT) {
                throw new IllegalArgumentException("expected START_OBJECT");
            }

            try (XContentParser parser = restRequest.contentParser()) {
                XContentParserUtils.ensureExpectedToken(
                        XContentParser.Token.START_OBJECT, parser.nextToken(), parser);
                PutChaosRuleRequest chaosRequest = PutChaosRuleRequest.parse(parser);
                log.info("CHAOS processing request - {}", chaosRequest);
                return channel ->
                        nodeClient.execute(
                                PutChaosRuleAction.INSTANCE,
                                chaosRequest,
                                new RestToXContentListener<>(channel));
            }
        }
    }
}
