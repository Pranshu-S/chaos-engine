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

import org.opensearch.action.admin.cluster.health.ClusterHealthResponse;
import org.opensearch.action.index.IndexResponse;
import org.opensearch.action.search.SearchResponse;
import org.opensearch.chaos.experiments.PacketDropInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.scope.NodeScope;
import org.opensearch.chaos.state.InterceptLayer;
import org.opensearch.chaos.transport.PutChaosRuleRequest;
import org.opensearch.transport.client.Client;

/**
 * Integration tests for packet drop injection functionality in the Chaos Engine. Tests network
 * packet loss simulation to verify system resilience under unreliable network conditions.
 */
public class PacketDropIT extends ChaosIntegTestCase {

    private static final long RULE_DURATION_MS = 15000;
    private static final int REQUESTS = 10;
    private static final int TIMEOUT_SECONDS = 1;

    /**
     * Tests packet drop injection with 70% drop rate on write requests. Verifies that some requests
     * fail due to simulated packet loss.
     */
    public void testPacketDropInjection() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;

        PacketDropInjection experiment = new PacketDropInjection(0.7, true, false);
        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        createChaosRule(
                new PutChaosRuleRequest(
                        createdTimestamp,
                        ruleStartTime,
                        ruleStartTime + RULE_DURATION_MS,
                        experiment,
                        List.of(scope),
                        InterceptLayer.TRANSPORT));

        int timeouts = 0;

        for (int i = 0; i < REQUESTS; i++) {
            try {
                client.prepareIndex("test-index")
                        .setSource("field", "value" + i)
                        .execute()
                        .actionGet(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            } catch (Exception e) {
                timeouts++;
            }
        }

        assertTrue("Expected some timeouts, got " + ", timeouts=" + timeouts, timeouts > 0);

        assertBusy(
                () -> {
                    try {
                        IndexResponse response =
                                client.prepareIndex("test-index")
                                        .setSource("field", "value")
                                        .execute()
                                        .actionGet(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                        assertNotNull(
                                "Indexing should succeed after rule expiration", response.getId());
                    } catch (Exception e) {
                        fail(
                                "Rule should have expired, but still getting errors: "
                                        + e.getMessage());
                    }
                },
                30,
                TimeUnit.SECONDS);
    }

    /** Tests drop rate 0.0 - no requests should be dropped since all are skipped. */
    public void testPacketDropSamplingZero() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;
        PacketDropInjection experiment = new PacketDropInjection(0.0, true, false);
        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        createChaosRule(
                new PutChaosRuleRequest(
                        createdTimestamp,
                        ruleStartTime,
                        ruleStartTime + RULE_DURATION_MS,
                        experiment,
                        List.of(scope),
                        InterceptLayer.TRANSPORT));

        int timeouts = 0;
        for (int i = 0; i < REQUESTS; i++) {
            try {
                client.prepareIndex("test-index")
                        .setSource("field", "value")
                        .execute()
                        .actionGet(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            } catch (Exception e) {
                timeouts++;
            }
        }
        assertEquals("Expected no timeouts for dropRate=0.0", 0, timeouts);

        assertBusy(
                () -> {
                    try {
                        IndexResponse response =
                                client.prepareIndex("test-index")
                                        .setSource("field", "value")
                                        .execute()
                                        .actionGet(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                        assertNotNull(
                                "Indexing should succeed after rule expiration", response.getId());
                    } catch (Exception e) {
                        fail(
                                "Rule should have expired, but still getting errors: "
                                        + e.getMessage());
                    }
                },
                30,
                TimeUnit.SECONDS);
    }

    /** Tests drop rate 0.5 - roughly half the requests should be dropped. */
    public void testPacketDropSamplingHalf() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;
        PacketDropInjection experiment = new PacketDropInjection(0.5, true, false);
        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        createChaosRule(
                new PutChaosRuleRequest(
                        createdTimestamp,
                        ruleStartTime,
                        ruleStartTime + RULE_DURATION_MS,
                        experiment,
                        List.of(scope),
                        InterceptLayer.TRANSPORT));

        int timeouts = 0;
        for (int i = 0; i < REQUESTS; i++) {
            try {
                client.prepareIndex("test-index")
                        .setSource("field", "value")
                        .execute()
                        .actionGet(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            } catch (Exception e) {
                timeouts++;
            }
        }
        assertTrue(
                "Expected some but not all failures with dropRate=0.5, got " + timeouts,
                timeouts > 0 && timeouts < REQUESTS);

        assertBusy(
                () -> {
                    try {
                        IndexResponse response =
                                client.prepareIndex("test-index")
                                        .setSource("field", "value")
                                        .execute()
                                        .actionGet(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                        assertNotNull(
                                "Indexing should succeed after rule expiration", response.getId());
                    } catch (Exception e) {
                        fail(
                                "Rule should have expired, but still getting errors: "
                                        + e.getMessage());
                    }
                },
                30,
                TimeUnit.SECONDS);
    }

    /** Tests drop rate 1.0 - all requests should be dropped. */
    public void testPacketDropSamplingFull() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;
        PacketDropInjection experiment = new PacketDropInjection(1.0, true, false);
        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        createChaosRule(
                new PutChaosRuleRequest(
                        createdTimestamp,
                        ruleStartTime,
                        ruleStartTime + RULE_DURATION_MS,
                        experiment,
                        List.of(scope),
                        InterceptLayer.TRANSPORT));

        int timeouts = 0;
        for (int i = 0; i < REQUESTS; i++) {
            try {
                client.prepareIndex("test-index")
                        .setSource("field", "value")
                        .execute()
                        .actionGet(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            } catch (Exception e) {
                timeouts++;
            }
        }
        assertEquals("Expected all failures with dropRate=1.0", REQUESTS, timeouts);

        assertBusy(
                () -> {
                    try {
                        IndexResponse response =
                                client.prepareIndex("test-index")
                                        .setSource("field", "value")
                                        .execute()
                                        .actionGet(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                        assertNotNull(
                                "Indexing should succeed after rule expiration", response.getId());
                    } catch (Exception e) {
                        fail(
                                "Rule should have expired, but still getting errors: "
                                        + e.getMessage());
                    }
                },
                30,
                TimeUnit.SECONDS);
    }

    public void testPacketDropTargeted() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;

        PacketDropInjection experiment = new PacketDropInjection(1.0, false, true);
        ActionScope actionScope = new ActionScope(List.of("indices:data/write/*"));
        NodeScope nodeScope = NodeScope.forRoles(List.of("data"));

        createChaosRule(
                new PutChaosRuleRequest(
                        createdTimestamp,
                        ruleStartTime,
                        ruleStartTime + RULE_DURATION_MS,
                        experiment,
                        List.of(actionScope, nodeScope),
                        InterceptLayer.TRANSPORT));

        try {
            client.prepareIndex("test-index")
                    .setSource("field", "value")
                    .execute()
                    .actionGet(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            fail("Expected indexing to fail due to packet drop");
        } catch (Exception ignored) {

        }

        SearchResponse searchResponse =
                client.prepareSearch("test-index")
                        .execute()
                        .actionGet(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertNotNull(
                "Search should succeed as it doesn't match write action scope", searchResponse);

        ClusterHealthResponse healthResponse =
                client.admin()
                        .cluster()
                        .prepareHealth()
                        .execute()
                        .actionGet(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertNotNull(
                "Cluster health should succeed as it doesn't match node scope", healthResponse);

        assertBusy(
                () -> {
                    try {
                        IndexResponse response =
                                client.prepareIndex("test-index")
                                        .setSource("field", "value")
                                        .execute()
                                        .actionGet(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                        assertNotNull(
                                "Indexing should succeed after rule expiration", response.getId());
                    } catch (Exception e) {
                        fail(
                                "Rule should have expired, but still getting errors: "
                                        + e.getMessage());
                    }
                },
                30,
                TimeUnit.SECONDS);
    }
}
