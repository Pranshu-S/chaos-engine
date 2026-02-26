/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.chaos.plugin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import org.junit.After;
import org.opensearch.chaos.transport.*;
import org.opensearch.chaos.transport.DeleteChaosRuleAction;
import org.opensearch.chaos.transport.DeleteChaosRuleRequest;
import org.opensearch.chaos.transport.PutChaosRuleAction;
import org.opensearch.chaos.transport.PutChaosRuleRequest;
import org.opensearch.chaos.transport.PutChaosRuleResponse;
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

    @Override
    protected Collection<Class<? extends Plugin>> nodePlugins() {
        return Collections.singletonList(ChaosPlugin.class);
    }

    private final List<String> createdRuleIds = new ArrayList<>();

    protected PutChaosRuleResponse createChaosRule(PutChaosRuleRequest request) throws Exception {
        PutChaosRuleResponse response =
                client().execute(PutChaosRuleAction.INSTANCE, request).get();
        createdRuleIds.add(response.getId());
        return response;
    }

    @After
    public void cleanupChaosRules() throws Exception {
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
