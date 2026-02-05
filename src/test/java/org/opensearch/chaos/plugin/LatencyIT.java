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

@ThreadLeakScope(ThreadLeakScope.Scope.NONE)
@OpenSearchIntegTestCase.ClusterScope(scope = OpenSearchIntegTestCase.Scope.SUITE, numDataNodes = 5)
public class LatencyIT extends OpenSearchIntegTestCase {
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

    public void testLatencyInjection() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long now = System.currentTimeMillis();

        XContentParser parser = XContentType.JSON.xContent().createParser(
                null, null, "{\"type\":\"latency\",\"delayMs\":500}"
        );
        parser.nextToken();
        LatencyInjection experiment = new LatencyInjection(parser);

        parser = XContentType.JSON.xContent().createParser(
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

    public void testLatencyJitter() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long now = System.currentTimeMillis();

        XContentParser parser = XContentType.JSON.xContent().createParser(
                null, null, "{\"type\":\"latency\",\"delayMs\":500,\"jitterMs\":250}"
        );
        parser.nextToken();
        LatencyInjection experiment = new LatencyInjection(parser);

        parser = XContentType.JSON.xContent().createParser(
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

    public void testLatencySampling() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long now = System.currentTimeMillis();

        XContentParser parser = XContentType.JSON.xContent().createParser(
                null, null, "{\"type\":\"latency\",\"delayMs\":500,\"sample\":1}"
        );
        parser.nextToken();
        LatencyInjection experiment = new LatencyInjection(parser);

        parser = XContentType.JSON.xContent().createParser(
                null, null, "{\"type\":\"action\",\"allow_globs\":[\"indices:data/write/*\"]}"
        );
        parser.nextToken();
        ActionScope scope = new ActionScope(parser);

        client.execute(
                PutChaosRuleAction.INSTANCE, new org.opensearch.chaos.transport.PutChaosRuleRequest(now, now, now + 60000, experiment, List.of(scope))
        ).get(10, TimeUnit.SECONDS);

        int Delayed = 0;

        for (int i = 0; i < 5; i++) {
            long start = System.currentTimeMillis();
            client.prepareIndex("test-index").setSource("field", "value").get();
            if (System.currentTimeMillis() - start >= 500) Delayed++;
        }
        assertTrue("Expected some Delayed Requests", Delayed>0);
    }

    public void testLatencyTargeted() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long now = System.currentTimeMillis();

        XContentParser parser = XContentType.JSON.xContent().createParser(
                null, null, "{\"type\":\"latency\", \"delayMs\":500}"
        );
        parser.nextToken();
        LatencyInjection experiment = new LatencyInjection(parser);

        parser = XContentType.JSON.xContent().createParser(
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
