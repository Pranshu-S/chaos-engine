/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.chaos.plugin;

import org.opensearch.action.index.IndexResponse;
import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.transport.*;
import org.opensearch.client.Client;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.opensearch.test.hamcrest.OpenSearchAssertions.assertAcked;

/**
 * Integration tests for automatic chaos rule expiration.
 * Tests time-based rule lifecycle and automatic cleanup after expiry.
 */
public class RuleExpiryIT extends ChaosIntegTestCase {

    /**
     * Tests automatic rule expiration based on endTimestamp.
     * Verifies that latency injection is active during the rule's lifetime,
     * then automatically stops after the rule expires.
     */
    public void testRuleExpiry() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        LatencyInjection latency = new LatencyInjection(5000L, null, null, null);
        ActionScope actionScope = new ActionScope(List.of("indices:data/write/index"));

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = System.currentTimeMillis();
        long ruleEndTime = ruleStartTime + TimeUnit.SECONDS.toMillis(10);

        PutChaosRuleRequest request = new PutChaosRuleRequest(
                createdTimestamp,
                ruleStartTime,
                ruleEndTime,
                latency,
                List.of(actionScope)
        );

        Client client = client();
        PutChaosRuleResponse response = client.execute(PutChaosRuleAction.INSTANCE, request).get();

        assertNotNull(response);

        long startTime = System.currentTimeMillis();
        while (System.currentTimeMillis() - startTime < 10000) {
            long now = System.currentTimeMillis();
            IndexResponse indexResponse = client.prepareIndex("test-index").setSource("field", "value").get();
            long duration = System.currentTimeMillis() - now;
            assertNotNull(indexResponse);
            assertTrue("Request should have taken more than 5000ms due to latency injection, and took " + duration + "ms", duration > 5000);
            Thread.sleep(1000);
        }
        Thread.sleep(1000);

        long fastStart = System.currentTimeMillis();
        client.prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - fastStart;
        assertTrue("Request should have taken less than 5000ms, and took " + duration + "ms", duration < 5000);
    }
}