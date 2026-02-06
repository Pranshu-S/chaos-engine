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
 * Integration tests for scheduled chaos rule activation.
 * Tests delayed rule activation with future start times.
 */
@ThreadLeakScope(ThreadLeakScope.Scope.NONE)
@OpenSearchIntegTestCase.ClusterScope(scope = OpenSearchIntegTestCase.Scope.SUITE, numDataNodes = 5)

public class SchedulingRuleIT extends OpenSearchIntegTestCase {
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
     * Tests scheduled rule activation with future start time.
     * Verifies that chaos experiments remain inactive before the scheduled start time,
     * then automatically activate when the start time is reached.
     */
    public void testSchedulingRule() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        LatencyInjection latency = new LatencyInjection(500L, null, null, null);
        ActionScope actionScope = new ActionScope(List.of("indices:data/write/*"));

        long ruleCreationTime = System.currentTimeMillis();
        long ruleStartTime = ruleCreationTime + TimeUnit.SECONDS.toMillis(2);
        long ruleEndTime = ruleCreationTime + TimeUnit.SECONDS.toMillis(15);

        PutChaosRuleRequest request = new PutChaosRuleRequest(
                ruleCreationTime,
                ruleStartTime,
                ruleEndTime,
                latency,
                List.of(actionScope)
        );

        Client client = client();
        PutChaosRuleResponse response = client.execute(PutChaosRuleAction.INSTANCE, request).get();

        assertNotNull(response);

        String ruleId = response.getId();

        long start = System.currentTimeMillis();
        client.prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - start;
        assertTrue("Should be fast before scheduled start", duration < 500);

        Thread.sleep(TimeUnit.SECONDS.toMillis(3));

        start = System.currentTimeMillis();
        client.prepareIndex("test-index").setSource("field", "value").get();
        duration = System.currentTimeMillis() - start;
        assertTrue("Should have 500ms latency after scheduled start (actual: " + duration + "ms)", duration >= 400);

        client.execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(ruleId)).get();
        ensureGreen();
    }
}