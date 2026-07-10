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

import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.scope.IndexScope;
import org.opensearch.chaos.state.InterceptLayer;
import org.opensearch.chaos.transport.PutChaosRuleRequest;
import org.opensearch.transport.client.Client;

/**
 * Integration tests for Index-level scope functionality. Validates that chaos experiments can be
 * scoped to specific indices using glob patterns.
 */
public class IndexScopeIT extends ChaosIntegTestCase {

    private static final long BASE_LATENCY_MS = 500;
    private static final long TIMING_TOLERANCE_MS = 200;
    private static final long SYSTEM_OVERHEAD_MS = 100;
    private static final long RULE_DURATION_MS = 10000;

    /** Tests that latency is applied only to a specific index matching the scope. */
    public void testIndexScopeMatchesTargetIndex() throws Exception {
        assertAcked(prepareCreate("logs-2024"));
        assertAcked(prepareCreate("metrics-2024"));
        ensureGreen();

        Client client = client();

        long now = System.currentTimeMillis();

        LatencyInjection experiment = new LatencyInjection(BASE_LATENCY_MS, null, null, null);
        IndexScope indexScope = new IndexScope(List.of("logs-*"));
        ActionScope actionScope = new ActionScope(List.of("indices:data/write/*"));

        createChaosRule(
                new PutChaosRuleRequest(
                        now,
                        now,
                        now + RULE_DURATION_MS,
                        experiment,
                        List.of(indexScope, actionScope),
                        InterceptLayer.TRANSPORT));

        // Write to logs-2024 should be delayed
        long start = System.currentTimeMillis();
        client.prepareIndex("logs-2024").setSource("msg", "hello").get();
        long duration = System.currentTimeMillis() - start;
        assertTrue(
                "Expected latency on logs-* index, got " + duration + "ms",
                duration >= BASE_LATENCY_MS - SYSTEM_OVERHEAD_MS);

        // Write to metrics-2024 should NOT be delayed
        start = System.currentTimeMillis();
        client.prepareIndex("metrics-2024").setSource("msg", "hello").get();
        duration = System.currentTimeMillis() - start;
        assertTrue(
                "Expected no latency on metrics-* index, got " + duration + "ms",
                duration < TIMING_TOLERANCE_MS);
    }

    /** Tests glob pattern matching with wildcard in the middle. */
    public void testIndexScopeGlobPattern() throws Exception {
        assertAcked(prepareCreate("app-logs-prod"));
        assertAcked(prepareCreate("app-logs-dev"));
        assertAcked(prepareCreate("system-logs-prod"));
        ensureGreen();

        Client client = client();

        long now = System.currentTimeMillis();

        LatencyInjection experiment = new LatencyInjection(BASE_LATENCY_MS, null, null, null);
        IndexScope indexScope = new IndexScope(List.of("app-logs-*"));
        ActionScope actionScope = new ActionScope(List.of("indices:data/write/*"));

        createChaosRule(
                new PutChaosRuleRequest(
                        now,
                        now,
                        now + RULE_DURATION_MS,
                        experiment,
                        List.of(indexScope, actionScope),
                        InterceptLayer.TRANSPORT));

        // app-logs-prod should be delayed
        long start = System.currentTimeMillis();
        client.prepareIndex("app-logs-prod").setSource("msg", "test").get();
        long duration = System.currentTimeMillis() - start;
        assertTrue(
                "Expected latency on app-logs-prod, got " + duration + "ms",
                duration >= BASE_LATENCY_MS - SYSTEM_OVERHEAD_MS);

        // app-logs-dev should also be delayed
        start = System.currentTimeMillis();
        client.prepareIndex("app-logs-dev").setSource("msg", "test").get();
        duration = System.currentTimeMillis() - start;
        assertTrue(
                "Expected latency on app-logs-dev, got " + duration + "ms",
                duration >= BASE_LATENCY_MS - SYSTEM_OVERHEAD_MS);

        // system-logs-prod should NOT be delayed
        start = System.currentTimeMillis();
        client.prepareIndex("system-logs-prod").setSource("msg", "test").get();
        duration = System.currentTimeMillis() - start;
        assertTrue(
                "Expected no latency on system-logs-prod, got " + duration + "ms",
                duration < TIMING_TOLERANCE_MS);
    }

    /** Tests multiple index patterns in a single scope. */
    public void testIndexScopeMultiplePatterns() throws Exception {
        assertAcked(prepareCreate("logs-2024"));
        assertAcked(prepareCreate("metrics-2024"));
        assertAcked(prepareCreate("traces-2024"));
        ensureGreen();

        Client client = client();

        long now = System.currentTimeMillis();

        LatencyInjection experiment = new LatencyInjection(BASE_LATENCY_MS, null, null, null);
        IndexScope indexScope = new IndexScope(List.of("logs-*", "metrics-*"));
        ActionScope actionScope = new ActionScope(List.of("indices:data/write/*"));

        createChaosRule(
                new PutChaosRuleRequest(
                        now,
                        now,
                        now + RULE_DURATION_MS,
                        experiment,
                        List.of(indexScope, actionScope),
                        InterceptLayer.TRANSPORT));

        // logs-2024 should be delayed
        long start = System.currentTimeMillis();
        client.prepareIndex("logs-2024").setSource("msg", "test").get();
        long duration = System.currentTimeMillis() - start;
        assertTrue(
                "Expected latency on logs-2024, got " + duration + "ms",
                duration >= BASE_LATENCY_MS - SYSTEM_OVERHEAD_MS);

        // metrics-2024 should be delayed
        start = System.currentTimeMillis();
        client.prepareIndex("metrics-2024").setSource("msg", "test").get();
        duration = System.currentTimeMillis() - start;
        assertTrue(
                "Expected latency on metrics-2024, got " + duration + "ms",
                duration >= BASE_LATENCY_MS - SYSTEM_OVERHEAD_MS);

        // traces-2024 should NOT be delayed
        start = System.currentTimeMillis();
        client.prepareIndex("traces-2024").setSource("msg", "test").get();
        duration = System.currentTimeMillis() - start;
        assertTrue(
                "Expected no latency on traces-2024, got " + duration + "ms",
                duration < TIMING_TOLERANCE_MS);
    }

    /** Tests that rule expiry works with index scope. */
    public void testIndexScopeExpiry() throws Exception {
        assertAcked(prepareCreate("logs-expiry"));
        ensureGreen();

        Client client = client();

        long now = System.currentTimeMillis();
        long shortDuration = 3000;

        LatencyInjection experiment = new LatencyInjection(BASE_LATENCY_MS, null, null, null);
        IndexScope indexScope = new IndexScope(List.of("logs-*"));
        ActionScope actionScope = new ActionScope(List.of("indices:data/write/*"));

        createChaosRule(
                new PutChaosRuleRequest(
                        now,
                        now,
                        now + shortDuration,
                        experiment,
                        List.of(indexScope, actionScope),
                        InterceptLayer.TRANSPORT));

        // Should be delayed while rule is active
        long start = System.currentTimeMillis();
        client.prepareIndex("logs-expiry").setSource("msg", "test").get();
        long duration = System.currentTimeMillis() - start;
        assertTrue(
                "Expected latency while rule active, got " + duration + "ms",
                duration >= BASE_LATENCY_MS - SYSTEM_OVERHEAD_MS);

        // After expiry should be fast
        assertBusy(
                () -> {
                    long s = System.currentTimeMillis();
                    client.prepareIndex("logs-expiry").setSource("msg", "test").get();
                    long d = System.currentTimeMillis() - s;
                    assertTrue("Should be fast after expiry, got " + d + "ms", d < TIMING_TOLERANCE_MS);
                },
                shortDuration + TIMING_TOLERANCE_MS,
                TimeUnit.MILLISECONDS);
    }
}
