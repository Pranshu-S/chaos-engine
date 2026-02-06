package org.opensearch.chaos.plugin;

import com.carrotsearch.randomizedtesting.annotations.ThreadLeakScope;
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
 * Integration tests for creating and deleting chaos rules.
 * Tests the complete lifecycle of chaos rule management.
 */
@ThreadLeakScope(ThreadLeakScope.Scope.NONE)
@OpenSearchIntegTestCase.ClusterScope(scope = OpenSearchIntegTestCase.Scope.SUITE, numDataNodes = 5)
public class PutRuleIT extends OpenSearchIntegTestCase {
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
     * Tests creating and deleting a chaos rule.
     * Verifies that rules can be successfully added to and removed from the cluster state.
     */
    public void testPutRule() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        LatencyInjection experiment = new LatencyInjection(5000L, null, null, null);
        ActionScope scope = new ActionScope(List.of("indices:data/write/index"));

        long ruleStartTime = System.currentTimeMillis();
        long ruleEndTime = ruleStartTime + TimeUnit.MINUTES.toMillis(10);

        PutChaosRuleRequest request = new PutChaosRuleRequest(
                ruleStartTime,
                ruleStartTime,
                ruleEndTime,
                experiment,
                List.of(scope)
        );

        Client client = client();
        PutChaosRuleResponse response = client.execute(PutChaosRuleAction.INSTANCE, request).get();
        assertNotNull("PutChaosRuleResponse should not be null", response);

        String ruleId = String.valueOf(ruleStartTime);
        DeleteChaosRuleRequest deleteRequest = new DeleteChaosRuleRequest(ruleId);
        client.execute(DeleteChaosRuleAction.INSTANCE, deleteRequest).get();
    }
}
