package org.opensearch.chaos.plugin;

import com.carrotsearch.randomizedtesting.annotations.ThreadLeakScope;
import org.opensearch.action.index.IndexResponse;
import org.opensearch.chaos.experiments.ErrorInjection;
import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.scope.NodeScope;
import org.opensearch.client.Client;
import org.opensearch.common.settings.Settings;
import org.opensearch.plugins.Plugin;
import org.opensearch.test.OpenSearchIntegTestCase;
import org.opensearch.core.xcontent.XContentParser;
import org.opensearch.common.xcontent.XContentType;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.opensearch.test.hamcrest.OpenSearchAssertions.assertAcked;

/**
 * Integration tests for error injection functionality in the Chaos Engine.
 * Tests basic error injection, sampling, and node-targeted scenarios.
 */
@ThreadLeakScope(ThreadLeakScope.Scope.NONE)
@OpenSearchIntegTestCase.ClusterScope(scope = OpenSearchIntegTestCase.Scope.SUITE, numDataNodes = 5)
public class ErrorInjectionIT extends OpenSearchIntegTestCase {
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
     * Tests basic error injection functionality targeted for ActionScope.
     */
    public void testErrorInjection() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long now = System.currentTimeMillis();
        ErrorInjection experiment = new ErrorInjection(500, "Chaos error", 1.0);
        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        client.execute(
                org.opensearch.chaos.transport.PutChaosRuleAction.INSTANCE,
                new org.opensearch.chaos.transport.PutChaosRuleRequest(now, now, now + 60000, experiment, List.of(scope))
        ).get(10, TimeUnit.SECONDS);

        try {
            client.prepareIndex("test-index").setSource("field", "value").get();
            fail("Expected error injection to cause failure");
        } catch (Exception e) {
            assertTrue("Expected chaos error", e.getMessage().contains("Chaos") || e.getCause() != null);
        }
    }

    /**
     * Tests sampling parameter - each request has a probabilistic chance (error rate) of failing.
     */
    public void testErrorInjectionSampling() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long now = System.currentTimeMillis();
        ErrorInjection experiment = new ErrorInjection(500, "Chaos error", 0.7);
        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        client.execute(
                org.opensearch.chaos.transport.PutChaosRuleAction.INSTANCE,
                new org.opensearch.chaos.transport.PutChaosRuleRequest(now, now, now + 500, experiment, List.of(scope))
        ).get(10, TimeUnit.SECONDS);

        int failures = 0;
        for (int i = 0; i < 10; i++) {
            try {
                client.prepareIndex("test-index").setSource("field", "value").get();
            } catch (Exception e) {
                if (e.getMessage().contains("Chaos")) {
                    failures++;
                }
            }
        }
        assertTrue("Expected at least 5 failures with 0.7 error rate", failures >= 5);

    }

    /**
     * Tests error injection scoped to specific nodes by role (data nodes only).
     */
    public void testErrorInjectionTargeted() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long now = System.currentTimeMillis();
        ErrorInjection experiment = new ErrorInjection(500, "Chaos error", 0.5);
        NodeScope nodeScope = NodeScope.forRoles(List.of("data"));

        client.execute(
                org.opensearch.chaos.transport.PutChaosRuleAction.INSTANCE,
                new org.opensearch.chaos.transport.PutChaosRuleRequest(now, now, now + 500, experiment, List.of(nodeScope))
        ).get(10, TimeUnit.SECONDS);

        boolean errorOccurred = false;
        for (int i = 0; i < 10; i++) {
            try {
                client.prepareIndex("test-index").setSource("field", "value").get();
            } catch (Exception e) {
                if (e.getMessage().contains("Chaos")) {
                    errorOccurred = true;
                    break;
                }
            }
        }
        assertTrue("Expected at least one chaos error", errorOccurred);

        Thread.sleep(600);
    }
}
