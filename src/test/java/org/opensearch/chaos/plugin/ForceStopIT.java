package org.opensearch.chaos.plugin;

import com.carrotsearch.randomizedtesting.annotations.ThreadLeakScope;
import org.opensearch.action.index.IndexResponse;
import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.transport.PutChaosRuleAction;
import org.opensearch.chaos.transport.PutChaosRuleRequest;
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
 * Integration tests for force stop functionality in the Chaos Engine.
 * Tests emergency shutdown of all active chaos experiments.
 */
@ThreadLeakScope(ThreadLeakScope.Scope.NONE)
@OpenSearchIntegTestCase.ClusterScope(scope = OpenSearchIntegTestCase.Scope.SUITE, numDataNodes = 5)
public class ForceStopIT extends OpenSearchIntegTestCase {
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
     * Tests force stop functionality - immediately disables all chaos experiments.
     * Verifies that active latency injection is bypassed after force stop is triggered.
     */
    public void testForceStop() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        LatencyInjection experiment = new LatencyInjection(500, null, null, null);

        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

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
        client.execute(PutChaosRuleAction.INSTANCE, request).get();

        long startBefore = System.currentTimeMillis();
        client.prepareIndex("test-index").setSource("field", "value1").get();
        long durationBefore = System.currentTimeMillis() - startBefore;
        assertTrue("Latency should be applied before force stop", durationBefore >= 400);

        org.opensearch.client.Response stopResponse = getRestClient().performRequest(new org.opensearch.client.Request("POST", "/_chaos/force_stop"));
        assertEquals(200, stopResponse.getStatusLine().getStatusCode());

        long startAfter = System.currentTimeMillis();
        IndexResponse response = client.prepareIndex("test-index").setSource("field", "value2").get();
        long durationAfter = System.currentTimeMillis() - startAfter;

        assertTrue("Indexing should be fast after force stop", durationAfter < 200);
        assertNotNull(response);
    }
}

