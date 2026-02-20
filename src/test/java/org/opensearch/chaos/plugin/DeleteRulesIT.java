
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

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.opensearch.test.hamcrest.OpenSearchAssertions.assertAcked;

/**
 * Integration tests for deleting chaos rules.
 * Tests that active chaos experiments are properly removed and deactivated.
 */
public class DeleteRulesIT extends ChaosIntegTestCase {

    /**
     * Tests deleting an active chaos rule.
     * Verifies that after deletion, the chaos experiment is immediately deactivated
     * and requests proceed without the injected behavior.
     */
    public void testDeleteRules() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        LatencyInjection latency = new LatencyInjection(500L, null, null, null);
        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp + TimeUnit.SECONDS.toMillis(5);
        long ruleEndTime = createdTimestamp + TimeUnit.SECONDS.toMillis(10);

        PutChaosRuleRequest request = new PutChaosRuleRequest(
                createdTimestamp,
                ruleStartTime,
                ruleEndTime,
                latency,
                List.of(scope)
        );
        PutChaosRuleResponse response = client().execute(PutChaosRuleAction.INSTANCE, request).get();
        assertNotNull("Response should not be null", response);

        String ruleId = response.getId();

        DeleteChaosRuleResponse deleteresponse = client().execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(ruleId)).get();
        assertTrue("Rule should be deleted", deleteresponse.isAcknowledged());

        Thread.sleep(5000);

        long startTime = System.currentTimeMillis();
        IndexResponse index = client().prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - startTime;
        assertTrue("Expected latency less than 500ms", duration < 500);

        ensureGreen();
    }

    /**
     * Tests deleting a rule that does not exist.
     * Verifies that the response is not acknowledged.
     */
    public void testDeleteNonExistentRule() throws Exception {
        DeleteChaosRuleResponse response = client().execute(
                DeleteChaosRuleAction.INSTANCE,
                new DeleteChaosRuleRequest("non-existent-rule-id")
        ).get();
        assertFalse("Deleting non-existent rule should not be acknowledged", response.isAcknowledged());
    }

    /**
     * Tests deleting a rule that has already expired.
     * Verifies that expired rules can be successfully removed from cluster state.
     */
    public void testDeleteExpiredRule() throws Exception {
        LatencyInjection latency = new LatencyInjection(500L, null, null, null);
        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        long past = System.currentTimeMillis() - TimeUnit.SECONDS.toMillis(20);
        PutChaosRuleRequest request = new PutChaosRuleRequest(
                past,
                past,
                past + TimeUnit.SECONDS.toMillis(5),
                latency,
                List.of(scope)
        );
        PutChaosRuleResponse putResponse = client().execute(PutChaosRuleAction.INSTANCE, request).get();
        assertNotNull("Put response should not be null", putResponse);

        String ruleId = putResponse.getId();

        DeleteChaosRuleResponse deleteResponse = client().execute(
                DeleteChaosRuleAction.INSTANCE,
                new DeleteChaosRuleRequest(putResponse.getId())
        ).get();
        assertTrue("Deleting an expired rule should be acknowledged", deleteResponse.isAcknowledged());
        client().execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(ruleId));
    }
}
