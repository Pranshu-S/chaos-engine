package org.opensearch.chaos.plugin;

import com.carrotsearch.randomizedtesting.annotations.ThreadLeakScope;
import org.opensearch.action.index.IndexResponse;
import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.transport.DeleteChaosRuleAction;
import org.opensearch.chaos.transport.DeleteChaosRuleRequest;
import org.opensearch.chaos.transport.PutChaosRuleAction;
import org.opensearch.client.Client;
import org.opensearch.common.settings.Settings;
import org.opensearch.plugins.Plugin;
import org.opensearch.test.OpenSearchIntegTestCase;
import org.opensearch.core.xcontent.XContentParser;
import org.opensearch.common.xcontent.XContentType;

import org.opensearch.chaos.scope.NodeScope;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.opensearch.test.hamcrest.OpenSearchAssertions.assertAcked;

/**
 * Integration tests for latency injection functionality in the Chaos Engine.
 * Tests basic latency injection, jitter, sampling, and node-targeted scenarios.
 */
@ThreadLeakScope(ThreadLeakScope.Scope.NONE)
@OpenSearchIntegTestCase.ClusterScope(scope = OpenSearchIntegTestCase.Scope.SUITE, numDataNodes = 5)
public class LatencyIT extends OpenSearchIntegTestCase {
    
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
     * Tests basic latency injection functionality targeted for ActionScope.
     */
    public void testLatencyInjection() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long now = System.currentTimeMillis();

        LatencyInjection experiment = new LatencyInjection(500, null, null, null);

        XContentParser parser = XContentType.JSON.xContent().createParser(
                null, null, "{\"type\":\"action\",\"allow_globs\":[\"indices:data/write/*\"]}"
        );
        parser.nextToken();
        ActionScope scope = new ActionScope(parser);

        client.execute(
                PutChaosRuleAction.INSTANCE, new org.opensearch.chaos.transport.PutChaosRuleRequest(now, now, now + 60000, experiment, List.of(scope))
        ).get(10, TimeUnit.SECONDS);

        long start =System.currentTimeMillis();
        IndexResponse response = client.prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - start;

        assertTrue("Expected latency injection", duration>=500);
        assertNotNull(response.getId());

        client.execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(response.getId())).get();
        ensureGreen();
    }

    /**
     * Tests jitter parameter - adds random delay (0 to jitterMs) to base delay, causing variable latency per request.
     */
    public void testLatencyJitter() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long now = System.currentTimeMillis();

        LatencyInjection experiment = new LatencyInjection(500, 250L, null, null);

        XContentParser parser = XContentType.JSON.xContent().createParser(
                null, null, "{\"type\":\"action\",\"allow_globs\":[\"indices:data/write/*\"]}"
        );
        parser.nextToken();
        ActionScope scope = new ActionScope(parser);

        client.execute(
                PutChaosRuleAction.INSTANCE, new org.opensearch.chaos.transport.PutChaosRuleRequest(now, now, now + 60000, experiment, List.of(scope))
        ).get(10, TimeUnit.SECONDS);

        for (int i = 0; i < 5; i++) {
            long start = System.currentTimeMillis();
            client.prepareIndex("test-index").setSource("field", "value").get();
            assertTrue("Expected latency injection due to jitter", System.currentTimeMillis() - start >= 500);
        }
    }

    /**
     * Tests sampling parameter - each request has a probabilistic chance (sample rate) of being delayed.
     */
    public void testLatencySampling() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long now = System.currentTimeMillis();

        LatencyInjection experiment = new LatencyInjection(500, null, 1.0, null);

        XContentParser parser = XContentType.JSON.xContent().createParser(
                null, null, "{\"type\":\"action\",\"allow_globs\":[\"indices:data/write/*\"]}"
        );
        parser.nextToken();
        ActionScope scope = new ActionScope(parser);

        client.execute(
                PutChaosRuleAction.INSTANCE, new org.opensearch.chaos.transport.PutChaosRuleRequest(now, now, now + 60000, experiment, List.of(scope))
        ).get(10, TimeUnit.SECONDS);

        int delayed = 0;

        for (int i = 0; i < 5; i++) {
            long start = System.currentTimeMillis();
            client.prepareIndex("test-index").setSource("field", "value").get();
            if (System.currentTimeMillis() - start >= 500) delayed++;
        }
        assertTrue("Expected some delayed requests", delayed > 0);
    }

    /**
     * Tests latency injection scoped to specific nodes by role (data nodes only).
     */
    public void testLatencyTargeted() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long now = System.currentTimeMillis();

        LatencyInjection experiment = new LatencyInjection(500, null, null, null);

        XContentParser parser = XContentType.JSON.xContent().createParser(
                null, null, "{\"type\":\"node\",\"roles\":[\"data\"]}"
        );
        parser.nextToken();
        NodeScope scope = new NodeScope(parser);

        client.execute(
                PutChaosRuleAction.INSTANCE, new org.opensearch.chaos.transport.PutChaosRuleRequest(now, now, now + 60000, experiment, List.of(scope))
        ).get(10, TimeUnit.SECONDS);

        long start = System.currentTimeMillis();
        IndexResponse response = client.prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - start;

        assertTrue("Expected latency injection", duration>=500);
        assertNotNull(response.getId());
    }
}
