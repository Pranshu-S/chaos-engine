/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.chaos.plugin;

import java.util.List;

import org.opensearch.action.bulk.BulkAction;
import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.state.ChaosMetadata;
import org.opensearch.chaos.state.InterceptLayer;
import org.opensearch.chaos.transport.DeleteChaosRuleAction;
import org.opensearch.chaos.transport.DeleteChaosRuleRequest;
import org.opensearch.chaos.transport.DeleteChaosRuleResponse;
import org.opensearch.chaos.transport.PutChaosRuleRequest;
import org.opensearch.chaos.transport.PutChaosRuleResponse;

/**
 * Integration tests for deleting chaos rules via the {@link DeleteChaosRuleAction} transport
 * action. Covers deletion of scheduled, non-existent, expired, and actively running rules.
 */
public class DeleteRulesIT extends ChaosIntegTestCase {

    private static final long LATENCY_MS = 500;
    private static final long TIMING_TOLERANCE_MS = 200;
    private static final long RULE_DURATION_MS = 2000;
    private static final long SCHEDULED_START_MS = 1000;

    /**
     * Tests deleting a scheduled (not yet active) chaos rule. Verifies that after deletion, the
     * rule does not activate and requests proceed without the injected behavior.
     */
    public void testDeleteRules() throws Exception {
        LatencyInjection latency = new LatencyInjection(LATENCY_MS, null, null, null);
        ActionScope scope = new ActionScope(List.of(BulkAction.NAME));

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp + SCHEDULED_START_MS;
        long ruleEndTime = ruleStartTime + RULE_DURATION_MS;

        PutChaosRuleRequest request =
                new PutChaosRuleRequest(
                        createdTimestamp,
                        ruleStartTime,
                        ruleEndTime,
                        latency,
                        List.of(scope),
                        InterceptLayer.TRANSPORT);
        PutChaosRuleResponse response = createChaosRule(request);

        String ruleId = response.getId();
        DeleteChaosRuleResponse deleteResponse =
                client().execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(ruleId))
                        .get();
        assertTrue("Rule should be deleted", deleteResponse.isAcknowledged());

        assertBusy(
                () -> {
                    ChaosMetadata meta =
                            ChaosMetadata.get(
                                    client().admin().cluster().prepareState().get().getState());
                    assertTrue(
                            "Rule should be removed from cluster state",
                            meta == null || meta.getRules().isEmpty());
                });

        assertBusy(
                () ->
                        assertTrue(
                                "Waiting past original start time",
                                System.currentTimeMillis() >= ruleStartTime));

        assertBusy(
                () -> {
                    long start = System.currentTimeMillis();
                    client().prepareIndex("test-index").setSource("field", "value").get();
                    long duration = System.currentTimeMillis() - start;
                    assertTrue(
                            "Should be fast after rule deletion", duration < TIMING_TOLERANCE_MS);
                });
    }

    /**
     * Tests deleting a rule that does not exist. Verifies that the response is not acknowledged.
     */
    public void testDeleteNonExistentRule() throws Exception {
        DeleteChaosRuleResponse response =
                client().execute(
                                DeleteChaosRuleAction.INSTANCE,
                                new DeleteChaosRuleRequest("non-existent-rule-id"))
                        .get();
        assertFalse(
                "Deleting non-existent rule should not be acknowledged", response.isAcknowledged());
    }

    /**
     * Tests deleting a rule that has already expired. Verifies that expired rules can be
     * successfully removed from cluster state.
     */
    public void testDeleteExpiredRule() throws Exception {
        LatencyInjection latency = new LatencyInjection(LATENCY_MS, null, null, null);
        ActionScope scope = new ActionScope(List.of(BulkAction.NAME));

        long past = System.currentTimeMillis() - (RULE_DURATION_MS * 2);
        PutChaosRuleRequest request =
                new PutChaosRuleRequest(
                        past,
                        past,
                        past + RULE_DURATION_MS,
                        latency,
                        List.of(scope),
                        InterceptLayer.TRANSPORT);
        PutChaosRuleResponse response = createChaosRule(request);

        DeleteChaosRuleResponse deleteResponse =
                client().execute(
                                DeleteChaosRuleAction.INSTANCE,
                                new DeleteChaosRuleRequest(response.getId()))
                        .get();
        assertTrue(
                "Deleting an expired rule should be acknowledged", deleteResponse.isAcknowledged());
    }

    /**
     * Tests that active chaos rules cannot be deleted before expiration. Verifies deletion
     * protection during the rule's active period, then confirms successful deletion after the rule
     * expires.
     */
    public void testDeleteOngoingActive() throws Exception {
        LatencyInjection latency = new LatencyInjection(LATENCY_MS, null, null, null);
        ActionScope actionScope = new ActionScope(List.of(BulkAction.NAME));

        long ruleCreationTime = System.currentTimeMillis();
        long ruleStartTime = ruleCreationTime;
        long ruleEndTime = ruleCreationTime + RULE_DURATION_MS;

        PutChaosRuleRequest request =
                new PutChaosRuleRequest(
                        ruleCreationTime,
                        ruleStartTime,
                        ruleEndTime,
                        latency,
                        List.of(actionScope),
                        InterceptLayer.TRANSPORT);
        PutChaosRuleResponse response = createChaosRule(request);

        DeleteChaosRuleResponse deleteAttempt =
                client().execute(
                                DeleteChaosRuleAction.INSTANCE,
                                new DeleteChaosRuleRequest(response.getId()))
                        .get();
        assertFalse("Active rule should not be deleted", deleteAttempt.isAcknowledged());

        ChaosMetadata meta =
                ChaosMetadata.get(client().admin().cluster().prepareState().get().getState());
        assertFalse("Rule should still be in cluster state", meta.getRules().isEmpty());

        assertBusy(
                () ->
                        assertTrue(
                                "Waiting for rule to expire",
                                System.currentTimeMillis() >= ruleEndTime));

        assertBusy(
                () -> {
                    DeleteChaosRuleResponse deleteResponse =
                            client().execute(
                                            DeleteChaosRuleAction.INSTANCE,
                                            new DeleteChaosRuleRequest(response.getId()))
                                    .get();
                    assertTrue(
                            "Should be able to delete after expiry",
                            deleteResponse.isAcknowledged());
                });
    }
}
