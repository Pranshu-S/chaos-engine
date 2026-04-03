/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.chaos.plugin;

import java.util.List;

import org.opensearch.chaos.blob.BlobScope;
import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.state.InterceptLayer;
import org.opensearch.chaos.transport.PutChaosRuleRequest;

/**
 * Integration tests for BlobScope targeting. Verifies that blob-scoped rules do not affect
 * transport-level operations like cluster health.
 */
public class BlobScopeIT extends ChaosIntegTestCase {

    private static final long LATENCY_MS = 500;
    private static final long RULE_DURATION_MS = 5000;
    private static final long TIMING_TOLERANCE_MS = 200;

    /**
     * Tests that a chaos rule scoped to blobs does not inject latency into transport-level
     * operations such as cluster health requests.
     */
    public void testBlobScopeDoesNotAffectTransport() throws Exception {
        BlobScope scope = new BlobScope(null, null);
        LatencyInjection experiment = new LatencyInjection(LATENCY_MS, null, null, null);

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;

        createChaosRule(
                new PutChaosRuleRequest(
                        createdTimestamp,
                        ruleStartTime,
                        ruleStartTime + RULE_DURATION_MS,
                        experiment,
                        List.of(scope),
                        InterceptLayer.BLOB));

        long start = System.currentTimeMillis();
        client().prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - start;
        assertTrue(
                "Blob-scoped rule should not affect transport operations, took " + duration + "ms",
                duration < TIMING_TOLERANCE_MS);
    }

    /**
     * Tests that a transport-scoped (ActionScope) rule does inject latency into transport-level
     * operations such as cluster health requests.
     */
    public void testTransportScopeAffectsTransport() throws Exception {
        LatencyInjection experiment = new LatencyInjection(LATENCY_MS, null, null, null);
        ActionScope scope = new ActionScope(List.of("indices:*"));

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;

        createChaosRule(
                new PutChaosRuleRequest(
                        createdTimestamp,
                        ruleStartTime,
                        ruleStartTime + RULE_DURATION_MS,
                        experiment,
                        List.of(scope),
                        InterceptLayer.TRANSPORT));

        long start = System.currentTimeMillis();
        client().prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - start;
        assertTrue(
                "Transport-scoped rule should inject latency, took " + duration + "ms",
                duration >= LATENCY_MS);
    }
}
