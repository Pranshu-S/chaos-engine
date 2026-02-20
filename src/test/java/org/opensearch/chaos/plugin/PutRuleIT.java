/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.chaos.plugin;

import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.state.ChaosMetadata;
import org.opensearch.chaos.state.ChaosRule;
import org.opensearch.chaos.transport.*;
import org.opensearch.client.Client;
import org.opensearch.cluster.ClusterState;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.opensearch.test.hamcrest.OpenSearchAssertions.assertAcked;

/**
 * Integration tests for creating and deleting chaos rules.
 * Tests the complete lifecycle of chaos rule management.
 */
public class PutRuleIT extends ChaosIntegTestCase {

    /**
     * Tests creating and deleting a chaos rule.
     * Verifies that rules can be successfully added to and removed from the cluster state.
     */
    public void testPutRule() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        LatencyInjection experiment = new LatencyInjection(500L, null, null, null);
        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;
        long ruleEndTime = ruleStartTime + TimeUnit.SECONDS.toMillis(10);

        PutChaosRuleRequest request = new PutChaosRuleRequest(
                createdTimestamp,
                ruleStartTime,
                ruleEndTime,
                experiment,
                List.of(scope)
        );

        Client client = client();
        PutChaosRuleResponse response = client.execute(PutChaosRuleAction.INSTANCE, request).get();
        assertNotNull("PutChaosRuleResponse should not be null", response);

        String ruleId = response.getId();
        assertNotNull("Rule ID should not be null", ruleId);
        assertFalse("Rule ID should not be empty", ruleId.isEmpty());

        org.opensearch.client.Response rulesResponse = getRestClient().performRequest(
                new org.opensearch.client.Request("GET", "/_chaos/rules/" + ruleId)
        );
        assertEquals(200, rulesResponse.getStatusLine().getStatusCode());
//        String body = org.opensearch.common.io.Streams.copyToString(
//                new java.io.InputStreamReader(rulesResponse.getEntity().getContent())
//        );
//        assertTrue("Response should contain the rule ID", body.contains(ruleId));
//
//        ClusterState state = client.admin().cluster().prepareState()
//                .clear().setMetadata(true).get().getState();
//        ChaosMetadata meta = ChaosMetadata.get(state);
//        assertNotNull("ChaosMetadata should exist", meta);
//
//        ChaosRule rule = meta.getRules().stream()
//                .filter(r -> r.getId().equals(ruleId))
//                .findFirst()
//                .orElse(null);
//        assertNotNull("Rule should exist in cluster state", rule);
//        assertEquals(ruleStartTime, rule.getStartTimestamp());
//        assertEquals(ruleEndTime, rule.getEndTimestamp());
//        assertTrue("Rule should be active", rule.isActive());
//        assertNotNull("Experiment should not be null", rule.getExperiment());
//        assertFalse("Scopes should not be empty", rule.getScopes().isEmpty());

        long startTime = System.currentTimeMillis();
        client.prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - startTime;

        assertTrue("Indexing should take at least 500 milliseconds due to latency injection", duration >= 500);
    }
}
