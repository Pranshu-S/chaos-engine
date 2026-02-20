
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
 * Integration tests for deletion protection of active chaos rules.
 * Tests that active rules cannot be deleted until they expire.
 */
public class DeleteOngoingActiveIT extends ChaosIntegTestCase {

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
            assertTrue("Expected no latency", System.currentTimeMillis() - now < 500);
        }

        while (System.currentTimeMillis() - ruleCreationTime < 10000) {
            DeleteChaosRuleResponse deleteAttempt = client.execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(response.getId())).get();
            assertFalse("Active rule should not be deleted", deleteAttempt.isAcknowledged());
            Thread.sleep(1000);
        }
        Thread.sleep(1500);
        DeleteChaosRuleResponse deleteResponse = client.execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(response.getId())).get();
        assertTrue("Rule should be deleted after expiration", deleteResponse.isAcknowledged());
    }
}
