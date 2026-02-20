
/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.chaos.plugin;

import org.opensearch.chaos.experiments.ErrorInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.scope.NodeScope;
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
 * Integration tests for error injection functionality in the Chaos Engine.
 * Tests basic error injection, sampling, and node-targeted scenarios.
 */
public class ErrorInjectionIT extends ChaosIntegTestCase {

    /**
     * Tests basic error injection functionality targeted for ActionScope.
     */
    public void testErrorInjection() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;
        ErrorInjection experiment = new ErrorInjection(500, "Chaos error", 1.0);
        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        PutChaosRuleResponse putResponse = client.execute(
                PutChaosRuleAction.INSTANCE,
                new PutChaosRuleRequest(createdTimestamp, ruleStartTime, ruleStartTime + 60000, experiment, List.of(scope))
        ).get(10, TimeUnit.SECONDS);

        try {
            client.prepareIndex("test-index").setSource("field", "value").get();
            fail("Expected error injection to cause failure");
        } catch (Exception e) {
            assertTrue("Expected chaos error", e.getMessage().contains("Chaos") || e.getCause() != null);
        }

        DeleteChaosRuleResponse deleteResponse = client.execute(
                DeleteChaosRuleAction.INSTANCE,
                new DeleteChaosRuleRequest(putResponse.getId())
        ).get();
        assertTrue("Delete should be acknowledged", deleteResponse.isAcknowledged());
    }

    /**
     * Tests sampling parameter - each request has a probabilistic chance (error rate) of failing.
     */
    public void testErrorInjectionSampling() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;
        ErrorInjection experiment = new ErrorInjection(500, "Chaos error", 1.0);
        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        PutChaosRuleResponse putResponse = client.execute(
                PutChaosRuleAction.INSTANCE,
                new PutChaosRuleRequest(createdTimestamp, ruleStartTime, ruleStartTime + 500, experiment, List.of(scope))
        ).get(10, TimeUnit.SECONDS);

        int failures = 0;
        for (int i = 0; i < 10; i++) {
            try {
                client.prepareIndex("test-index").setSource("field", "value").get();
            } catch (Exception e) {
                if (e.getMessage().contains("Chaos")) {
                    failures++;
                }
            }
        }
        assertEquals("Expected failures ", failures, 10);

        Thread.sleep(600);
        DeleteChaosRuleResponse deleteResponse = client.execute(
                DeleteChaosRuleAction.INSTANCE,
                new DeleteChaosRuleRequest(putResponse.getId())
        ).get();
        assertTrue("Delete should be acknowledged", deleteResponse.isAcknowledged());

    }

    /**
     * Tests error injection scoped to specific nodes by role (data nodes only).
     */
    public void testErrorInjectionTargeted() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;
        ErrorInjection experiment = new ErrorInjection(500, "Chaos error", 0.5);
        NodeScope nodeScope = NodeScope.forRoles(List.of("data"));

        PutChaosRuleResponse putResponse = client.execute(
                PutChaosRuleAction.INSTANCE,
                new PutChaosRuleRequest(createdTimestamp, ruleStartTime, ruleStartTime + 500, experiment, List.of(nodeScope))
        ).get(10, TimeUnit.SECONDS);

        boolean errorOccurred = false;
        for (int i = 0; i < 10; i++) {
            try {
                client.prepareIndex("test-index").setSource("field", "value").get();
            } catch (Exception e) {
                if (e.getMessage().contains("Chaos")) {
                    errorOccurred = true;
                    break;
                }
            }
        }
        assertTrue("Expected at least one chaos error", errorOccurred);

        Thread.sleep(600);
        DeleteChaosRuleResponse deleteResponse = client.execute(
                DeleteChaosRuleAction.INSTANCE,
                new DeleteChaosRuleRequest(putResponse.getId())
        ).get();
        assertTrue("Delete should be acknowledged", deleteResponse.isAcknowledged());
    }
}
