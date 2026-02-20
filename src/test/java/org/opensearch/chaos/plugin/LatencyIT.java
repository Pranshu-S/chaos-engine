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
import org.opensearch.chaos.scope.NodeScope;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.opensearch.test.hamcrest.OpenSearchAssertions.assertAcked;

/**
 * Integration tests for latency injection functionality in the Chaos Engine.
 * Tests basic latency injection, jitter, sampling, and node-targeted scenarios.
 */
public class LatencyIT extends ChaosIntegTestCase {

    private static final long BASE_LATENCY_MS = 500;
    private static final long JITTER_MS = 200;
    private static final long MAX_LATENCY_WITH_JITTER_MS = BASE_LATENCY_MS + JITTER_MS;

    /**
     * Tests basic latency injection functionality targeted for ActionScope.
     */
    public void testLatencyInjection() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;

        LatencyInjection experiment = new LatencyInjection(BASE_LATENCY_MS, null, null, null);

        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        var putResponse = client.execute(
                PutChaosRuleAction.INSTANCE, new PutChaosRuleRequest(createdTimestamp, ruleStartTime, ruleStartTime + 60000, experiment, List.of(scope))
        ).get(10, TimeUnit.SECONDS);

        long start =System.currentTimeMillis();
        IndexResponse response = client.prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - start;

        assertTrue("Expected latency injection", duration >= BASE_LATENCY_MS);
        assertNotNull(response.getId());

        DeleteChaosRuleResponse deleteResponse = client.execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(putResponse.getId())).get();
        assertTrue(deleteResponse.isAcknowledged());
        ensureGreen();
    }

    /**
     * Tests jitter parameter - adds random delay (0 to jitterMs) to base delay, causing variable latency per request.
     */
    public void testLatencyJitter() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;

        LatencyInjection experiment = new LatencyInjection(BASE_LATENCY_MS, JITTER_MS, null, null);

        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        var putResponse = client.execute(
                PutChaosRuleAction.INSTANCE, new PutChaosRuleRequest(createdTimestamp, ruleStartTime, ruleStartTime + 60000, experiment, List.of(scope))
        ).get(10, TimeUnit.SECONDS);

        Set<Long> latencies = new HashSet<>();

        for (int i = 0; i < 5; i++) {
            long start = System.currentTimeMillis();
            client.prepareIndex("test-index").setSource("field", "value").get();
            long time = System.currentTimeMillis() - start;
            assertTrue("Expected latency injection due to jitter", time >= BASE_LATENCY_MS && time <= MAX_LATENCY_WITH_JITTER_MS);
            latencies.add(time);
        }
        assertTrue("Expected multiple Latency values", latencies.size() > 1);
        DeleteChaosRuleResponse deleteResponse = client.execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(putResponse.getId())).get();
        assertTrue(deleteResponse.isAcknowledged());
    }

    /**
     * Tests sampling parameter - each request has a probabilistic chance (sample rate) of being delayed.
     */
    public void testLatencySampling() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;

        LatencyInjection experiment = new LatencyInjection(BASE_LATENCY_MS, null, 1.0, null);

        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        var putResponse = client.execute(
                PutChaosRuleAction.INSTANCE, new PutChaosRuleRequest(createdTimestamp, ruleStartTime, ruleStartTime + 60000, experiment, List.of(scope))
        ).get(10, TimeUnit.SECONDS);

        int delayed = 0;

        for (int i = 0; i < 5; i++) {
            long start = System.currentTimeMillis();
            client.prepareIndex("test-index").setSource("field", "value").get();
            if (System.currentTimeMillis() - start >= BASE_LATENCY_MS) delayed++;
        }
        assertTrue("Expected delayed requests", delayed == 5);

        DeleteChaosRuleResponse deleteResponse = client.execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(putResponse.getId())).get();
        assertTrue(deleteResponse.isAcknowledged());
    }

    /**
     * Tests latency injection scoped to specific nodes by role (data nodes only).
     */
    public void testLatencyTargeted() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;

        LatencyInjection experiment = new LatencyInjection(BASE_LATENCY_MS, null, null, null);

        NodeScope scope = NodeScope.forRoles(List.of("data"));

        var putResponse = client.execute(
                PutChaosRuleAction.INSTANCE, new PutChaosRuleRequest(createdTimestamp, ruleStartTime, ruleStartTime + 60000, experiment, List.of(scope))
        ).get(10, TimeUnit.SECONDS);

        long start = System.currentTimeMillis();
        IndexResponse response = client.prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - start;

        assertTrue("Expected latency injection", duration >= BASE_LATENCY_MS);
        assertNotNull(response.getId());

        String managerNode = internalCluster().getNodeNames()[0];
        long managerStart = System.currentTimeMillis();
        internalCluster().client(managerNode).admin().cluster().prepareHealth().get();
        long managerDuration = System.currentTimeMillis() - managerStart;
        assertTrue("Cluster manager node operations should not be delayed", managerDuration < BASE_LATENCY_MS);


        DeleteChaosRuleResponse deleteResponse = client.execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(putResponse.getId())).get();
        assertTrue(deleteResponse.isAcknowledged());
    }
}
