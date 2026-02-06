package org.opensearch.chaos.plugin;

import com.carrotsearch.randomizedtesting.annotations.ThreadLeakScope;
import org.opensearch.action.index.IndexResponse;
import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.transport.*;
import org.opensearch.client.Client;
import org.opensearch.common.settings.Settings;
import org.opensearch.plugins.Plugin;
import org.opensearch.test.OpenSearchIntegTestCase;


import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.opensearch.test.hamcrest.OpenSearchAssertions.assertAcked;

/**
 * Integration tests for deletion protection of active chaos rules.
 * Tests that active rules cannot be deleted until they expire.
 */
@ThreadLeakScope(ThreadLeakScope.Scope.NONE)
@OpenSearchIntegTestCase.ClusterScope(scope = OpenSearchIntegTestCase.Scope.SUITE, numDataNodes = 5)

public class DeleteOngoingActiveIT extends OpenSearchIntegTestCase {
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
        return Collections.singletonList(ChaosPlugin.class);
    }
    
    /**
     * Tests that active chaos rules cannot be deleted before expiration.
     * Verifies deletion protection during the rule's active period,
     * then confirms successful deletion after the rule expires.
     */
    public void testDeleteOngoingActive() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        LatencyInjection latency = new LatencyInjection(5000L, null, null, null);
        ActionScope actionScope = new ActionScope(List.of("indices:data/write/index"));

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

        long startTime = System.currentTimeMillis();

        while (System.currentTimeMillis() - startTime < 2000) {
            Thread.sleep(100);
        }

        while (System.currentTimeMillis() - startTime < 10000) {
            DeleteChaosRuleResponse deleteAttempt = client.execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(response.getId())).get();
            assertFalse("Active rule should not be deleted", deleteAttempt.isAcknowledged());
            Thread.sleep(1000);
        }
        Thread.sleep(1500);
        DeleteChaosRuleResponse deleteResponse = client.execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(response.getId())).get();
        assertTrue("Rule should be deleted after expiration", deleteResponse.isAcknowledged());
    }
}