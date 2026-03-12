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

import org.opensearch.action.bulk.BulkAction;
import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.state.ChaosMetadata;
import org.opensearch.chaos.transport.PutChaosRuleRequest;
import org.opensearch.client.Client;

/**
 * Tests scheduled rule activation with future start time. Verifies that chaos experiments remain
 * inactive before the scheduled start time, then automatically activate when the start time is
 * reached.
 */
public class SchedulingRuleIT extends ChaosIntegTestCase {

    private static final long LATENCY_MS = 500;
    private static final long SCHEDULE_START_TIME_MS = 2000;
    private static final long RULE_DURATION_MS = 2000;
    private static final long TIMING_TOLERANCE_MS = 200;

    public void testSchedulingRule() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long ruleCreationTime = System.currentTimeMillis();
        long ruleStartTime = ruleCreationTime + SCHEDULE_START_TIME_MS;
        long ruleEndTime = ruleStartTime + RULE_DURATION_MS;

        LatencyInjection latency = new LatencyInjection(LATENCY_MS, null, null, null);
        ActionScope actionScope = new ActionScope(List.of(BulkAction.NAME));

        createChaosRule(
                new PutChaosRuleRequest(
                        ruleCreationTime,
                        ruleStartTime,
                        ruleEndTime,
                        latency,
                        List.of(actionScope)));

        assertBusy(
                () -> {
                    ChaosMetadata meta =
                            ChaosMetadata.get(
                                    client.admin().cluster().prepareState().get().getState());
                    assertFalse(
                            "Rule should be present in cluster state", meta.getRules().isEmpty());
                },
                SCHEDULE_START_TIME_MS + TIMING_TOLERANCE_MS,
                TimeUnit.MILLISECONDS);

        long start = System.currentTimeMillis();
        client.prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - start;
        assertTrue("Should be fast before scheduled start", duration < TIMING_TOLERANCE_MS);

        assertBusy(
                () -> {
                    assertTrue(
                            "Waiting till scheduled start ",
                            System.currentTimeMillis()
                                    >= ruleStartTime);
                });

        start = System.currentTimeMillis();
        client.prepareIndex("test-index").setSource("field", "value").get();
        duration = System.currentTimeMillis() - start;
        assertTrue("Should be delayed after scheduled start", duration >= LATENCY_MS);

        assertBusy(
                () -> {
                    ChaosMetadata meta =
                            ChaosMetadata.get(
                                    client.admin().cluster().prepareState().get().getState());
                    assertTrue(
                            "Rule should be removed from cluster state", meta.getRules().isEmpty());
                },
                RULE_DURATION_MS + TIMING_TOLERANCE_MS,
                TimeUnit.MILLISECONDS);

        start = System.currentTimeMillis();
        client.prepareIndex("test-index").setSource("field", "value").get();
        duration = System.currentTimeMillis() - start;
        assertTrue("Should be fast after rule expiry", duration < TIMING_TOLERANCE_MS);
    }
}
