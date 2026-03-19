/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.rest;

import static org.opensearch.rest.RestRequest.Method.DELETE;

import java.io.IOException;
import java.util.List;

import org.opensearch.chaos.transport.DeleteChaosRuleAction;
import org.opensearch.chaos.transport.DeleteChaosRuleRequest;
import org.opensearch.rest.BaseRestHandler;
import org.opensearch.rest.RestRequest;
import org.opensearch.rest.action.RestToXContentListener;
import org.opensearch.transport.client.node.NodeClient;

public class RestDeleteChaosRuleAction extends BaseRestHandler {

    @Override
    public String getName() {
        return "delete_chaos_rule_action";
    }

    @Override
    public List<Route> routes() {
        return List.of(new Route(DELETE, "/_chaos/rules/{rule_id}"));
    }

    @Override
    protected RestChannelConsumer prepareRequest(RestRequest restRequest, NodeClient nodeClient)
            throws IOException {
        String ruleId = restRequest.param("rule_id");
        DeleteChaosRuleRequest deleteRequest = new DeleteChaosRuleRequest(ruleId);

        return channel ->
                nodeClient.execute(
                        DeleteChaosRuleAction.INSTANCE,
                        deleteRequest,
                        new RestToXContentListener<>(channel));
    }
}
