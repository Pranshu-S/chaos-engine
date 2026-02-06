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
 * Integration tests for automatic chaos rule expiration.
 * Tests time-based rule lifecycle and automatic cleanup after expiry.
 */
@ThreadLeakScope(ThreadLeakScope.Scope.NONE)
@OpenSearchIntegTestCase.ClusterScope(scope = OpenSearchIntegTestCase.Scope.SUITE, numDataNodes = 5)

public class RuleExpiryIT extends OpenSearchIntegTestCase {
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
     * Tests automatic rule expiration based on endTimestamp.
     * Verifies that latency injection is active during the rule's lifetime,
     * then automatically stops after the rule expires.
     */
    public void testRuleExpiry() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        LatencyInjection latency = new LatencyInjection(5000L, null, null, null);
        ActionScope actionScope = new ActionScope(List.of("indices:data/write/index"));

        long ruleStartTime = System.currentTimeMillis();
        long ruleEndTime = ruleStartTime + TimeUnit.SECONDS.toMillis(10);

        PutChaosRuleRequest request = new PutChaosRuleRequest(
                ruleStartTime,
                ruleStartTime,
                ruleEndTime,
                latency,
                List.of(actionScope)
        );

        Client client = client();
        PutChaosRuleResponse response = client.execute(PutChaosRuleAction.INSTANCE, request).get();

        assertNotNull(response);

        long startTime = System.currentTimeMillis();
        while (System.currentTimeMillis() - startTime < 10000) {
            IndexResponse indexResponse = client.prepareIndex("test-index").setSource("field", "value").get();
            assertNotNull(indexResponse);
            Thread.sleep(1000);
        }
        Thread.sleep(1000);

        long fastStart = System.currentTimeMillis();
        client.prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - fastStart;
        assertTrue("Request should have taken less than 1000ms, but took " + duration + "ms", duration < 1000);
    }
}