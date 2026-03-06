/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.chaos.plugin;

import static org.opensearch.test.hamcrest.OpenSearchAssertions.assertAcked;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.After;
import org.junit.Before;
import org.opensearch.chaos.transport.DeleteChaosRuleAction;
import org.opensearch.chaos.transport.DeleteChaosRuleRequest;
import org.opensearch.chaos.transport.PutChaosRuleAction;
import org.opensearch.chaos.transport.PutChaosRuleRequest;
import org.opensearch.chaos.transport.PutChaosRuleResponse;
import org.opensearch.client.Client;
import org.opensearch.common.settings.Settings;
import org.opensearch.plugins.Plugin;
import org.opensearch.test.OpenSearchIntegTestCase;

import com.carrotsearch.randomizedtesting.annotations.ThreadLeakScope;

/**
 * Base class for Chaos Engine integration tests. Provides common cluster configuration with 3
 * cluster_manager nodes and 2 data nodes.
 */
@ThreadLeakScope(ThreadLeakScope.Scope.NONE)
@OpenSearchIntegTestCase.ClusterScope(scope = OpenSearchIntegTestCase.Scope.SUITE, numDataNodes = 5)
public abstract class ChaosIntegTestCase extends OpenSearchIntegTestCase {

    private static final long TIMING_TOLERANCE_MS = 200;
    private static final long RULE_DURATION_MS = 5000;

    @Override
    protected Settings nodeSettings(int nodeOrdinal) {
        if (nodeOrdinal < 3) {
            return Settings.builder()
                    .put(super.nodeSettings(nodeOrdinal))
                    .put("node.roles", "cluster_manager")
                    .build();
        } else {
            return Settings.builder()
                    .put(super.nodeSettings(nodeOrdinal))
                    .put("node.roles", "data")
                    .build();
        }
    }

    protected Client client;

    @Before
    protected void start() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();
        client = client();
    }

    @Override
    protected Collection<Class<? extends Plugin>> nodePlugins() {
        return Collections.singletonList(ChaosPlugin.class);
    }

    private final List<String> createdRuleIds = new ArrayList<>();

    protected PutChaosRuleResponse createChaosRule(PutChaosRuleRequest request) throws Exception {
        PutChaosRuleResponse response =
                client().execute(PutChaosRuleAction.INSTANCE, request).get();
        createdRuleIds.add(response.getId());
        assertNotNull("Rule is created", response.getId());
        return response;
    }
    
    public void timeoutRules() throws Exception {
        assertBusy(
                () -> {
                    long startTime = System.currentTimeMillis();
                    client.prepareIndex("test-index").setSource("field", "value").get();
                    long expiryCheck = System.currentTimeMillis() - startTime;
                    assertTrue(
                            "Should be fast after rule expiration",
                            expiryCheck < TIMING_TOLERANCE_MS);
                },
                RULE_DURATION_MS + TIMING_TOLERANCE_MS,
                TimeUnit.MILLISECONDS);
    }

    @After
    public void cleanupChaosRules() throws Exception {
        timeoutRules();
        for (String id : createdRuleIds) {
            try {
                client().execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(id))
                        .get();
            } catch (Exception e) {
                logger.info("Cleanup of rule {} failed: {}", id, e.getMessage());
            }
        }
        createdRuleIds.clear();

        // Wait for cluster state to propagate to all nodes
        ensureGreen();
    }
}
