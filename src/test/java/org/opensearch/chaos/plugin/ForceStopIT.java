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
import org.opensearch.chaos.transport.PutChaosRuleAction;
import org.opensearch.chaos.transport.PutChaosRuleRequest;
import org.opensearch.transport.client.Client;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.opensearch.test.hamcrest.OpenSearchAssertions.assertAcked;

/**
 * Integration tests for force stop functionality in the Chaos Engine.
 * Tests emergency shutdown of all active chaos experiments.
 */
public class ForceStopIT extends ChaosIntegTestCase {

    /**
     * Tests force stop functionality - immediately disables all chaos experiments.
     * Verifies that active latency injection is bypassed after force stop is triggered.
     */
    public void testForceStop() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        LatencyInjection experiment = new LatencyInjection(500, null, null, null);

        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        long ruleStartTime = System.currentTimeMillis();
        long ruleEndTime = ruleStartTime + TimeUnit.MINUTES.toMillis(10);

        PutChaosRuleRequest request = new PutChaosRuleRequest(
                ruleStartTime,
                ruleStartTime,
                ruleEndTime,
                experiment,
                List.of(scope)
        );
        Client client = client();
        client.execute(PutChaosRuleAction.INSTANCE, request).get();
        getRestClient().performRequest(new org.opensearch.client.Request("POST", "/_chaos/force_stop"));

        long start = System.currentTimeMillis();
        IndexResponse response = client.prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - start;

        assertTrue("Indexing should be fast after force stop", duration < 500);
        assertNotNull(response);
    }
}
