/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.chaos.plugin;

import static org.opensearch.test.hamcrest.OpenSearchAssertions.assertAcked;

import java.util.List;

import org.opensearch.action.bulk.BulkAction;
import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.state.ChaosMetadata;
import org.opensearch.chaos.state.ChaosRule;
import org.opensearch.chaos.state.InterceptLayer;
import org.opensearch.chaos.transport.PutChaosRuleRequest;
import org.opensearch.chaos.transport.PutChaosRuleResponse;
import org.opensearch.cluster.ClusterState;
import org.opensearch.transport.client.Client;

/**
 * Tests creating a chaos rule and verifying cluster state. Verifies that rules are properly stored
 * in cluster metadata with correct properties.
 */
public class PutRuleIT extends ChaosIntegTestCase {

    private static final long RULE_DURATION_MS = 5000;
    private static final long TIMING_TOLERANCE_MS = 200;
    private static final long DELAY_MS = 500;

    public void testPutRule() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        LatencyInjection experiment = new LatencyInjection(DELAY_MS, null, null, null);
        ActionScope scope = new ActionScope(List.of(BulkAction.NAME));

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;
        long ruleEndTime = ruleStartTime + RULE_DURATION_MS;

        Client client = client();

        PutChaosRuleResponse response =
                createChaosRule(
                        new PutChaosRuleRequest(
                                createdTimestamp,
                                ruleStartTime,
                                ruleEndTime,
                                experiment,
                                List.of(scope),
                                InterceptLayer.TRANSPORT));

        ClusterState state =
                client.admin().cluster().prepareState().clear().setMetadata(true).get().getState();

        ChaosMetadata meta = ChaosMetadata.get(state);

        assertNotNull("ChaosMetadata should exist", meta);

        ChaosRule rule =
                meta.getRules().stream()
                        .filter(r -> r.getId().equals(response.getId()))
                        .findFirst()
                        .orElse(null);

        assertNotNull("Rule should exist in cluster state", rule);
        assertEquals(ruleStartTime, rule.getStartTimestamp());
        assertEquals(ruleEndTime, rule.getEndTimestamp());
        assertTrue("Rule should be active", rule.isActive());
        assertNotNull("Experiment should not be null", rule.getExperiment());
        assertFalse("Scopes should not be empty", rule.getActiveScopes().isEmpty());

        long startTime = System.currentTimeMillis();
        client.prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - startTime;

        assertTrue(
                "Indexing should take at least 500 milliseconds due to latency injection",
                duration >= DELAY_MS);

        assertBusy(
                () -> {
                    long start = System.currentTimeMillis();
                    client.prepareIndex("test-index").setSource("field", "value").get();
                    long expiryCheck = System.currentTimeMillis() - start;
                    assertTrue(
                            "Should be fast after rule expiration",
                            expiryCheck < TIMING_TOLERANCE_MS);
                });
    }
}
