/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.chaos.plugin;

import static org.opensearch.test.hamcrest.OpenSearchAssertions.assertAcked;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.scope.NodeScope;
import org.opensearch.chaos.state.InterceptLayer;
import org.opensearch.chaos.transport.PutChaosRuleRequest;
import org.opensearch.transport.client.Client;

/**
 * Integration tests for latency injection functionality in the Chaos Engine. Tests basic latency
 * injection, jitter, sampling, and node-targeted scenarios.
 */
public class LatencyIT extends ChaosIntegTestCase {

    private static final long BASE_LATENCY_MS = 500;
    private static final long JITTER_MS = 200;
    private static final long TIMING_TOLERANCE_MS = 200;
    private static final long SYSTEM_OVERHEAD_MS = 100;
    private static final long SHORT_RULE_DURATION_MS = 5000;
    private static final long LONG_RULE_DURATION_MS = 10000;

    /** Tests basic latency injection functionality targeted for ActionScope. */
    public void testLatencyInjection() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;

        LatencyInjection experiment = new LatencyInjection(BASE_LATENCY_MS, null, null, null);

        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        createChaosRule(
                new PutChaosRuleRequest(
                        createdTimestamp,
                        ruleStartTime,
                        ruleStartTime + SHORT_RULE_DURATION_MS,
                        experiment,
                        List.of(scope),
                        InterceptLayer.TRANSPORT));

        long start = System.currentTimeMillis();
        client.prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - start;
        assertTrue("Expected latency injection", duration >= BASE_LATENCY_MS - SYSTEM_OVERHEAD_MS);

        assertBusy(
                () -> {
                    long startTime = System.currentTimeMillis();
                    client.prepareIndex("test-index").setSource("field", "value").get();
                    long expiryCheck = System.currentTimeMillis() - startTime;
                    assertTrue(
                            "Should be fast after rule expiration",
                            expiryCheck < TIMING_TOLERANCE_MS);
                },
                SHORT_RULE_DURATION_MS + TIMING_TOLERANCE_MS,
                TimeUnit.MILLISECONDS);
    }

    /**
     * Tests jitter parameter - adds random delay (0 to jitterMs) to base delay, causing variable
     * latency per request.
     */
    public void testLatencyJitter() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;

        LatencyInjection experiment = new LatencyInjection(BASE_LATENCY_MS, JITTER_MS, null, null);

        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        createChaosRule(
                new PutChaosRuleRequest(
                        createdTimestamp,
                        ruleStartTime,
                        ruleStartTime + LONG_RULE_DURATION_MS,
                        experiment,
                        List.of(scope),
                        InterceptLayer.TRANSPORT));

        Set<Long> latencies = new HashSet<>();

        for (int i = 0; i < 5; i++) {
            long start = System.currentTimeMillis();
            client.prepareIndex("test-index").setSource("field", "value").get();
            long time = System.currentTimeMillis() - start;
            assertTrue(
                    "Expected latency injection due to jitter " + ", actual: " + time + "ms",
                    time >= BASE_LATENCY_MS - SYSTEM_OVERHEAD_MS);
            latencies.add(time);
        }
        assertTrue("Expected multiple Latency values", latencies.size() > 1);

        assertBusy(
                () -> {
                    long startTime = System.currentTimeMillis();
                    client.prepareIndex("test-index").setSource("field", "value").get();
                    long expiryCheck = System.currentTimeMillis() - startTime;
                    assertTrue(
                            "Should be fast after rule expiration",
                            expiryCheck < TIMING_TOLERANCE_MS);
                },
                LONG_RULE_DURATION_MS + TIMING_TOLERANCE_MS,
                TimeUnit.MILLISECONDS);
    }

    /** Tests sampling rate 0.0 - no requests should be delayed since all are skipped. */
    public void testLatencySamplingZero() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;

        LatencyInjection experiment = new LatencyInjection(BASE_LATENCY_MS, null, 0.0, null);

        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        createChaosRule(
                new PutChaosRuleRequest(
                        createdTimestamp,
                        ruleStartTime,
                        ruleStartTime + SHORT_RULE_DURATION_MS,
                        experiment,
                        List.of(scope),
                        InterceptLayer.TRANSPORT));

        int delayed = 0;

        for (int i = 0; i < 10; i++) {
            long start = System.currentTimeMillis();
            client.prepareIndex("test-index").setSource("field", "value").get();
            if (System.currentTimeMillis() - start >= BASE_LATENCY_MS) delayed++;
        }

        assertEquals("Expected no delayed requests for sampling=0.0", 0, delayed);

        assertBusy(
                () -> {
                    long startTime = System.currentTimeMillis();
                    client.prepareIndex("test-index").setSource("field", "value").get();
                    long expiryCheck = System.currentTimeMillis() - startTime;
                    assertTrue(
                            "Should be fast after rule expiration",
                            expiryCheck < TIMING_TOLERANCE_MS);
                },
                SHORT_RULE_DURATION_MS + TIMING_TOLERANCE_MS,
                TimeUnit.MILLISECONDS);
    }

    /** Tests sampling rate 0.5 - roughly half the requests should be delayed. */
    public void testLatencySamplingHalf() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;

        LatencyInjection experiment = new LatencyInjection(BASE_LATENCY_MS, null, 0.5, null);

        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        createChaosRule(
                new PutChaosRuleRequest(
                        createdTimestamp,
                        ruleStartTime,
                        ruleStartTime + SHORT_RULE_DURATION_MS,
                        experiment,
                        List.of(scope),
                        InterceptLayer.TRANSPORT));

        int delayed = 0;

        for (int i = 0; i < 10; i++) {
            long start = System.currentTimeMillis();
            client.prepareIndex("test-index").setSource("field", "value").get();
            if (System.currentTimeMillis() - start >= BASE_LATENCY_MS) delayed++;
        }

        assertTrue(
                "Expected some but not all delayed requests with sample=0.5, got " + delayed,
                delayed > 0 && delayed < 10);

        assertBusy(
                () -> {
                    long startTime = System.currentTimeMillis();
                    client.prepareIndex("test-index").setSource("field", "value").get();
                    long expiryCheck = System.currentTimeMillis() - startTime;
                    assertTrue(
                            "Should be fast after rule expiration",
                            expiryCheck < TIMING_TOLERANCE_MS);
                },
                SHORT_RULE_DURATION_MS + TIMING_TOLERANCE_MS,
                TimeUnit.MILLISECONDS);
    }

    /** Tests sampling rate 1.0 - all requests should be delayed. */
    public void testLatencySamplingFull() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;

        LatencyInjection experiment = new LatencyInjection(BASE_LATENCY_MS, null, 1.0, null);

        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        createChaosRule(
                new PutChaosRuleRequest(
                        createdTimestamp,
                        ruleStartTime,
                        ruleStartTime + SHORT_RULE_DURATION_MS,
                        experiment,
                        List.of(scope),
                        InterceptLayer.TRANSPORT));

        int delayed = 0;

        for (int i = 0; i < 5; i++) {
            long start = System.currentTimeMillis();
            client.prepareIndex("test-index").setSource("field", "value").get();
            if (System.currentTimeMillis() - start >= BASE_LATENCY_MS) delayed++;
        }

        assertEquals("Expected all delayed requests with sample=1.0", 5, delayed);

        assertBusy(
                () -> {
                    long startTime = System.currentTimeMillis();
                    client.prepareIndex("test-index").setSource("field", "value").get();
                    long expiryCheck = System.currentTimeMillis() - startTime;
                    assertTrue(
                            "Should be fast after rule expiration",
                            expiryCheck < TIMING_TOLERANCE_MS);
                },
                SHORT_RULE_DURATION_MS + TIMING_TOLERANCE_MS,
                TimeUnit.MILLISECONDS);
    }

    /** Tests latency injection scoped to specific nodes by role (data nodes only). */
    public void testLatencyTargeted() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;

        LatencyInjection experiment = new LatencyInjection(BASE_LATENCY_MS, null, null, null);

        NodeScope nodeScope = NodeScope.forRoles(List.of("data"));
        ActionScope actionScope = new ActionScope(List.of("indices:data/write/*"));

        createChaosRule(
                new PutChaosRuleRequest(
                        createdTimestamp,
                        ruleStartTime,
                        ruleStartTime + SHORT_RULE_DURATION_MS,
                        experiment,
                        List.of(nodeScope, actionScope),
                        InterceptLayer.TRANSPORT));

        long start = System.currentTimeMillis();

        client.prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - start;

        assertTrue("Expected latency injection", duration >= BASE_LATENCY_MS - SYSTEM_OVERHEAD_MS);

        long startRead = System.currentTimeMillis();
        client().prepareSearch("test-index").get();
        long readDuration = System.currentTimeMillis() - startRead;
        assertTrue("Read Operation should not be delayed", readDuration < TIMING_TOLERANCE_MS);

        long managerStart = System.currentTimeMillis();
        client().admin().cluster().prepareHealth().get();
        long managerDuration = System.currentTimeMillis() - managerStart;
        assertTrue(
                "Cluster manager node operations should not be delayed",
                managerDuration < TIMING_TOLERANCE_MS);

        assertBusy(
                () -> {
                    long startTime = System.currentTimeMillis();
                    client.prepareIndex("test-index").setSource("field", "value").get();
                    long expiryCheck = System.currentTimeMillis() - startTime;
                    assertTrue(
                            "Should be fast after rule expiration",
                            expiryCheck < TIMING_TOLERANCE_MS);
                },
                SHORT_RULE_DURATION_MS + TIMING_TOLERANCE_MS,
                TimeUnit.MILLISECONDS);
    }
}
