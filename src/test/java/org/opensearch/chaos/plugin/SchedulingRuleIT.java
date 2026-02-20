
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
import org.opensearch.chaos.transport.*;
import org.opensearch.client.Client;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.opensearch.test.hamcrest.OpenSearchAssertions.assertAcked;

/**
 * Integration tests for scheduled chaos rule activation.
 * Tests delayed rule activation with future start times.
 */
public class SchedulingRuleIT extends ChaosIntegTestCase {

    /**
     * Tests scheduled rule activation with future start time.
     * Verifies that chaos experiments remain inactive before the scheduled start time,
     * then automatically activate when the start time is reached.
     */
    public void testSchedulingRule() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        LatencyInjection latency = new LatencyInjection(500L, null, null, null);
        ActionScope actionScope = new ActionScope(List.of("indices:data/write/*"));

        long ruleCreationTime = System.currentTimeMillis();
        long ruleStartTime = ruleCreationTime + TimeUnit.SECONDS.toMillis(2);
        long ruleEndTime = ruleCreationTime + TimeUnit.SECONDS.toMillis(15);

        PutChaosRuleRequest request = new PutChaosRuleRequest(
                ruleCreationTime,
                ruleStartTime,
                ruleEndTime,
                latency,
                List.of(actionScope)
        );

        Client client = client();
        PutChaosRuleResponse response = client.execute(PutChaosRuleAction.INSTANCE, request).get();

        assertNotNull(response);

        String ruleId = response.getId();

        long start = System.currentTimeMillis();
        client.prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - start;
        assertTrue("Should be fast before scheduled start", duration < 500);

        Thread.sleep(TimeUnit.SECONDS.toMillis(3));

        for (int i = 0; i < 5; i++){
            start = System.currentTimeMillis();
            client.prepareIndex("test-index").setSource("field", "value").get();
            duration = System.currentTimeMillis() - start;
            assertTrue("Should have 500ms latency after scheduled start (actual: " + duration + "ms)", duration >= 400);

        }
        Thread.sleep(TimeUnit.SECONDS.toMillis(16));

        start = System.currentTimeMillis();
        client.prepareIndex("test-index").setSource("field", "value").get();
        duration = System.currentTimeMillis() - start;
        assertTrue("Should be fast again after rule expiration", duration < 500);

        DeleteChaosRuleResponse deleteResponse = client.execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(ruleId)).get();
        assertTrue("Delete Acknowledged", deleteResponse.isAcknowledged());
        ensureGreen();
    }
}
