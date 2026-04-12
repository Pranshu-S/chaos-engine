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

import org.opensearch.action.bulk.BulkAction;
import org.opensearch.action.index.IndexResponse;
import org.opensearch.chaos.experiments.ErrorInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.scope.NodeScope;
import org.opensearch.chaos.state.InterceptLayer;
import org.opensearch.chaos.transport.PutChaosRuleRequest;
import org.opensearch.transport.client.Client;

/**
 * Integration tests for error injection functionality in the Chaos Engine. Tests basic error
 * injection, sampling, and node-targeted scenarios.
 */
public class ErrorInjectionIT extends ChaosIntegTestCase {

    private static final int ERROR_CODE = 500;
    private static final String ERROR_MESSAGE = "Chaos error";
    private static final long SHORT_RULE_DURATION_MS = 2000;
    private static final int REQUESTS = 10;

    /** Tests basic error injection functionality targeted for ActionScope. */
    public void testErrorInjection() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;
        ErrorInjection experiment = new ErrorInjection(ERROR_CODE, ERROR_MESSAGE, 1.0);
        ActionScope scope = new ActionScope(List.of(BulkAction.NAME));

        createChaosRule(
                new PutChaosRuleRequest(
                        createdTimestamp,
                        ruleStartTime,
                        ruleStartTime + SHORT_RULE_DURATION_MS,
                        experiment,
                        List.of(scope),
                        InterceptLayer.TRANSPORT));

        try {
            client.prepareIndex("test-index").setSource("field", "value").get();
            fail("Expected error injection to cause failure");
        } catch (Exception e) {
            assertTrue("Expected chaos error", e.getMessage().contains("Chaos"));
        }

        assertBusy(
                () -> {
                    try {
                        IndexResponse response =
                                client.prepareIndex("test-index").setSource("field", "value").get();
                        assertNotNull(
                                "Indexing should succeed after rule expiration", response.getId());
                    } catch (Exception e) {
                        if (e.getMessage() != null && e.getMessage().contains("Chaos")) {
                            fail("Rule should have expired, but still getting chaos errors");
                        }
                        throw e;
                    }
                });
    }

    /** Tests error rate 0.0 - no requests should fail since all are skipped. */
    public void testErrorInjectionSamplingZero() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;
        ErrorInjection experiment = new ErrorInjection(ERROR_CODE, ERROR_MESSAGE, 0.0);
        ActionScope scope = new ActionScope(List.of(BulkAction.NAME));

        createChaosRule(
                new PutChaosRuleRequest(
                        createdTimestamp,
                        ruleStartTime,
                        ruleStartTime + SHORT_RULE_DURATION_MS,
                        experiment,
                        List.of(scope),
                        InterceptLayer.TRANSPORT));

        int failures = 0;
        for (int i = 0; i < REQUESTS; i++) {
            try {
                client.prepareIndex("test-index").setSource("field", "value").get();
            } catch (Exception e) {
                if (e.getMessage().contains("Chaos")) {
                    failures++;
                }
            }
        }
        assertEquals("Expected no failures for errorRate=0.0", 0, failures);

        assertBusy(
                () -> {
                    try {
                        IndexResponse response =
                                client.prepareIndex("test-index").setSource("field", "value").get();
                        assertNotNull(
                                "Indexing should succeed after rule expiration", response.getId());
                    } catch (Exception e) {
                        if (e.getMessage() != null && e.getMessage().contains("Chaos")) {
                            fail("Rule should have expired, but still getting chaos errors");
                        }
                        throw e;
                    }
                });
    }

    /** Tests error rate 0.5 - roughly some of the requests should fail. */
    public void testErrorInjectionSamplingHalf() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;
        ErrorInjection experiment = new ErrorInjection(ERROR_CODE, ERROR_MESSAGE, 0.5);
        ActionScope scope = new ActionScope(List.of(BulkAction.NAME));

        createChaosRule(
                new PutChaosRuleRequest(
                        createdTimestamp,
                        ruleStartTime,
                        ruleStartTime + SHORT_RULE_DURATION_MS,
                        experiment,
                        List.of(scope),
                        InterceptLayer.TRANSPORT));

        int failures = 0;
        for (int i = 0; i < REQUESTS; i++) {
            try {
                client.prepareIndex("test-index").setSource("field", "value").get();
            } catch (Exception e) {
                if (e.getMessage().contains("Chaos")) {
                    failures++;
                }
            }
        }
        assertTrue(
                "Expected some but not all failures with errorRate=0.5, got " + failures,
                failures > 0 && failures < 10);

        assertBusy(
                () -> {
                    try {
                        IndexResponse response =
                                client.prepareIndex("test-index").setSource("field", "value").get();
                        assertNotNull(
                                "Indexing should succeed after rule expiration", response.getId());
                    } catch (Exception e) {
                        if (e.getMessage() != null && e.getMessage().contains("Chaos")) {
                            fail("Rule should have expired, but still getting chaos errors");
                        }
                        throw e;
                    }
                });
    }

    /** Tests error rate 1.0 - all requests should fail. */
    public void testErrorInjectionSamplingFull() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;
        ErrorInjection experiment = new ErrorInjection(ERROR_CODE, ERROR_MESSAGE, 1.0);
        ActionScope scope = new ActionScope(List.of(BulkAction.NAME));

        createChaosRule(
                new PutChaosRuleRequest(
                        createdTimestamp,
                        ruleStartTime,
                        ruleStartTime + SHORT_RULE_DURATION_MS,
                        experiment,
                        List.of(scope),
                        InterceptLayer.TRANSPORT));

        int failures = 0;
        for (int i = 0; i < REQUESTS; i++) {
            try {
                client.prepareIndex("test-index").setSource("field", "value").get();
            } catch (Exception e) {
                if (e.getMessage().contains("Chaos")) {
                    failures++;
                }
            }
        }
        assertEquals("Expected all failures with errorRate=1.0", 10, failures);

        assertBusy(
                () -> {
                    try {
                        IndexResponse response =
                                client.prepareIndex("test-index").setSource("field", "value").get();
                        assertNotNull(
                                "Indexing should succeed after rule expiration", response.getId());
                    } catch (Exception e) {
                        if (e.getMessage() != null && e.getMessage().contains("Chaos")) {
                            fail("Rule should have expired, but still getting chaos errors");
                        }
                        throw e;
                    }
                });
    }

    /** Tests error injection scoped to specific nodes by role (data nodes only). */
    public void testErrorInjectionTargeted() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;
        ErrorInjection experiment = new ErrorInjection(ERROR_CODE, ERROR_MESSAGE, 1.0);

        NodeScope nodeScope = NodeScope.forRoles(List.of("data"));
        ActionScope actionScope = new ActionScope(List.of(BulkAction.NAME));

        createChaosRule(
                new PutChaosRuleRequest(
                        createdTimestamp,
                        ruleStartTime,
                        ruleStartTime + SHORT_RULE_DURATION_MS,
                        experiment,
                        List.of(nodeScope, actionScope),
                        InterceptLayer.TRANSPORT));

        try {
            client.prepareIndex("test-index").setSource("field", "value").get();
            fail("Expected error injection to cause failure");
        } catch (Exception e) {
            assertTrue(
                    "Expected chaos error",
                    e.getMessage().contains("Chaos") || e.getCause() != null);
        }

        assertNotNull("Read operation should succeed", client().prepareSearch("test-index").get());

        assertNotNull(
                "Cluster manager node operations should succeed",
                client().admin().cluster().prepareHealth().get());

        assertBusy(
                () -> {
                    try {
                        IndexResponse response =
                                client.prepareIndex("test-index").setSource("field", "value").get();
                        assertNotNull(
                                "Indexing should succeed after rule expiration", response.getId());
                    } catch (Exception e) {
                        if (e.getMessage() != null && e.getMessage().contains("Chaos")) {
                            fail("Rule should have expired, but still getting chaos errors");
                        }
                        throw e;
                    }
                });
    }
}
