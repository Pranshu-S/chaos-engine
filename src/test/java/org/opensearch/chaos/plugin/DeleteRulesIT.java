package org.opensearch.chaos.plugin;

import com.carrotsearch.randomizedtesting.annotations.ThreadLeakScope;
import org.opensearch.action.index.IndexResponse;
import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.transport.*;
import org.opensearch.client.Client;
import org.opensearch.common.settings.Settings;
import org.opensearch.core.index.Index;
import org.opensearch.plugins.Plugin;
import org.opensearch.test.OpenSearchIntegTestCase;


import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.opensearch.test.hamcrest.OpenSearchAssertions.assertAcked;

/**
 * Integration tests for deleting chaos rules.
 * Tests that active chaos experiments are properly removed and deactivated.
 */
@ThreadLeakScope(ThreadLeakScope.Scope.NONE)
@OpenSearchIntegTestCase.ClusterScope(scope = OpenSearchIntegTestCase.Scope.SUITE, numDataNodes = 5)

public class DeleteRulesIT extends OpenSearchIntegTestCase {
    /**
     * Configures node roles for the test cluster.
     * First 3 nodes are cluster_manager only, last 2 are data only.
     */
    @Override
    protected Settings nodeSettings(int nodeOrdinal) {
        if (nodeOrdinal < 3) {
            // First 3 nodes: cluster_manager only
            return Settings.builder()
                    .put(super.nodeSettings(nodeOrdinal))
                    .put("node.roles", "cluster_manager")
                    .build();
        } else {
            // Last 2 nodes: data only
            return Settings.builder()
                    .put(super.nodeSettings(nodeOrdinal))
                    .put("node.roles", "data")
                    .build();
        }
    }
    @Override
    protected Collection<Class<? extends Plugin>> nodePlugins() {
        return Collections.singleton(ChaosPlugin.class);
    }

    /**
     * Tests deleting an active chaos rule.
     * Verifies that after deletion, the chaos experiment is immediately deactivated
     * and requests proceed without the injected behavior.
     */
    public void testDeleteRules() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        LatencyInjection latency = new LatencyInjection(5000L, null, null, null);
        ActionScope scope = new ActionScope(List.of("indices:data/write/index"));

        long ruleStartTime = System.currentTimeMillis();
        long ruleEndTime = ruleStartTime + TimeUnit.MINUTES.toMillis(10);

        PutChaosRuleRequest request = new PutChaosRuleRequest(
                ruleStartTime,
                ruleStartTime,
                ruleEndTime,
                latency,
                List.of(scope)
        );
        PutChaosRuleResponse response = client().execute(PutChaosRuleAction.INSTANCE, request).get();
        String ruleId = response.getId();
        client().execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(ruleId)).get();

        Thread.sleep(1000);

        long startTime = System.currentTimeMillis();
        IndexResponse index = client().prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - startTime;
        assertTrue("Expected latency less than 500ms", duration < 500);
    }
}