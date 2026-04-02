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
import java.util.concurrent.TimeUnit;

import org.opensearch.action.bulk.BulkAction;
import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.state.ChaosMetadata;
import org.opensearch.chaos.state.InterceptLayer;
import org.opensearch.chaos.transport.PutChaosRuleRequest;
import org.opensearch.transport.client.Client;

/**
 * Integration tests for chaos rule expiry behavior. Verifies that rules become inactive after their
 * endTimestamp and stop affecting requests.
 */
public class RuleExpiryIT extends ChaosIntegTestCase {

    private static final long BASE_LATENCY_MS = 500;
    private static final long TIMING_TOLERANCE_MS = 200;
    private static final long RULE_DURATION_MS = 2000;

    /** Tests that a rule expires after its endTimestamp and stops affecting requests. */
    public void testRuleExpiry() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();
        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;
        long ruleEndTime = ruleStartTime + RULE_DURATION_MS;
        LatencyInjection experiment = new LatencyInjection(BASE_LATENCY_MS, null, null, null);
        ActionScope scope = new ActionScope(List.of(BulkAction.NAME));

        createChaosRule(
                new PutChaosRuleRequest(
                        createdTimestamp,
                        ruleStartTime,
                        ruleEndTime,
                        experiment,
                        List.of(scope),
                        InterceptLayer.TRANSPORT));

        assertBusy(
                () -> {
                    ChaosMetadata meta =
                            ChaosMetadata.get(
                                    client.admin().cluster().prepareState().get().getState());
                    assertFalse(
                            "Rule should be present in cluster state", meta.getRules().isEmpty());
                });

        long start = System.currentTimeMillis();
        client.prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - start;
        assertTrue("Should be delayed while rule is active", duration >= BASE_LATENCY_MS);

        assertBusy(
                () -> {
                    assertTrue(
                            "Waiting till rule expiry", System.currentTimeMillis() >= ruleEndTime);
                },
                RULE_DURATION_MS + TIMING_TOLERANCE_MS,
                TimeUnit.MILLISECONDS);

        assertBusy(
                () -> {
                    ChaosMetadata meta =
                            ChaosMetadata.get(
                                    client.admin().cluster().prepareState().get().getState());
                    assertTrue(
                            "Rule should be removed from cluster state", meta.getRules().isEmpty());
                });

        start = System.currentTimeMillis();
        client.prepareIndex("test-index").setSource("field", "value").get();
        duration = System.currentTimeMillis() - start;
        assertTrue("Should be fast after rule expiry", duration < TIMING_TOLERANCE_MS);
    }
}
