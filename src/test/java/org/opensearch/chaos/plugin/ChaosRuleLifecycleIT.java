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
import org.opensearch.chaos.transport.DeleteChaosRuleAction;
import org.opensearch.chaos.transport.DeleteChaosRuleRequest;
import org.opensearch.chaos.transport.DeleteChaosRuleResponse;
import org.opensearch.chaos.transport.PutChaosRuleAction;
import org.opensearch.chaos.transport.PutChaosRuleRequest;
import org.opensearch.chaos.transport.PutChaosRuleResponse;
import org.opensearch.client.Client;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.opensearch.test.hamcrest.OpenSearchAssertions.assertAcked;

/**
 * Integration tests for chaos rule lifecycle management.
 * Tests creating, deleting, expiring, and force stopping chaos rules.
 */
public class ChaosRuleLifecycleIT extends ChaosIntegTestCase {

    /**
     * Tests creating and deleting a chaos rule.
     * Verifies that rules can be successfully added to and removed from the cluster state.
     */
    public void testPutAndDeleteRule() throws Exception {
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

        long startTime = System.currentTimeMillis();
        client.prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - startTime;

        assertTrue("Indexing should take at least 500 milliseconds due to latency injection", duration >= 500);

        String ruleId = response.getId();
        DeleteChaosRuleRequest deleteRequest = new DeleteChaosRuleRequest(ruleId);
        client.execute(DeleteChaosRuleAction.INSTANCE, deleteRequest).get();
    }

    /**
     * Tests that active chaos rules cannot be deleted before expiration.
     * Verifies deletion protection during the rule's active period,
     * then confirms successful deletion after the rule expires.
     */
    public void testDeleteOngoingActive() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        LatencyInjection latency = new LatencyInjection(500L, null, null, null);
        ActionScope actionScope = new ActionScope(List.of("indices:data/write/*"));

        Client client = client();
        long ruleCreationTime = System.currentTimeMillis();
        long ruleStartTime = ruleCreationTime + TimeUnit.SECONDS.toMillis(2);
        long ruleEndTime = ruleCreationTime + TimeUnit.SECONDS.toMillis(10);
        PutChaosRuleRequest request = new PutChaosRuleRequest(
                ruleCreationTime,
                ruleStartTime,
                ruleEndTime,
                latency,
                List.of(actionScope)
        );
        PutChaosRuleResponse response = client.execute(PutChaosRuleAction.INSTANCE, request).get();
        assertNotNull("Response should not be null", response);

        while (System.currentTimeMillis() - ruleCreationTime < 2000) {
            Thread.sleep(100);
            long now = System.currentTimeMillis();
            client().prepareIndex("test-index").setSource("key", "value").get();
            if (System.currentTimeMillis() < ruleStartTime) {
                assertTrue("Expected no latency before rule starts", System.currentTimeMillis() - now < 500);
            }

        }

        while (System.currentTimeMillis() - ruleCreationTime < 10000) {
            DeleteChaosRuleResponse deleteAttempt = client.execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(response.getId())).get();
            assertFalse("Active rule should not be deleted", deleteAttempt.isAcknowledged());
            Thread.sleep(1000);
        }
        Thread.sleep(2000);
        long currentTime = System.currentTimeMillis();
        IndexResponse indexResponse = client.prepareIndex("test-index").setSource("key", "value").get();
        long duration = System.currentTimeMillis() - currentTime;
        assertTrue("Rule should be fast after expiration",duration < 500);

        DeleteChaosRuleResponse deleteResponse = client.execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(response.getId())).get();
        assertTrue(deleteResponse.isAcknowledged());
        ensureGreen();
    }

    /**
     * Tests automatic rule expiration based on endTimestamp.
     * Verifies that latency injection is active during the rule's lifetime,
     * then automatically stops after the rule expires.
     */
    public void testRuleExpiry() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        LatencyInjection latency = new LatencyInjection(500L, null, null, null);
        ActionScope actionScope = new ActionScope(List.of("indices:data/write/*"));

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;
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
            assertTrue("Request should have taken more than 500ms due to latency injection, and took " + duration + "ms", duration > 500);
            Thread.sleep(1000);
        }
        Thread.sleep(1000);

        long fastStart = System.currentTimeMillis();
        client.prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - fastStart;
        assertTrue("Request should have taken less than 500ms, and took " + duration + "ms", duration < 500);

        DeleteChaosRuleResponse deleteResponse = client.execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(response.getId())).get();
        assertTrue(deleteResponse.isAcknowledged());
    }

    /**
     * Tests force stop functionality - immediately disables all chaos experiments.
     * Verifies that active latency injection is bypassed after force stop is triggered.
     */
    public void testForceStop() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        LatencyInjection experiment = new LatencyInjection(500, null, null, null);

        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;
        long ruleEndTime = ruleStartTime + TimeUnit.MINUTES.toMillis(10);

        PutChaosRuleRequest request = new PutChaosRuleRequest(
                createdTimestamp,
                ruleStartTime,
                ruleEndTime,
                experiment,
                List.of(scope)
        );
        Client client = client();
        PutChaosRuleResponse putResponse = client.execute(PutChaosRuleAction.INSTANCE, request).get();

        long startBefore = System.currentTimeMillis();
        client.prepareIndex("test-index").setSource("field", "value1").get();
        long durationBefore = System.currentTimeMillis() - startBefore;
        assertTrue("Latency should be applied before force stop", durationBefore >= 500);

        for (int i = 0; i < 5; i++) {
            getRestClient().performRequest(new org.opensearch.client.Request("POST", "/_chaos/force_stop"));
        }
        Thread.sleep(200);

        long startAfter = System.currentTimeMillis();
        IndexResponse response = client.prepareIndex("test-index").setSource("field", "value2").get();
        long durationAfter = System.currentTimeMillis() - startAfter;

        assertTrue("Indexing should be fast after force stop", durationAfter < 500);
        assertNotNull(response);

        DeleteChaosRuleResponse deleteResponse = client.execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(putResponse.getId())).get();
        assertTrue(deleteResponse.isAcknowledged());
    }
}
