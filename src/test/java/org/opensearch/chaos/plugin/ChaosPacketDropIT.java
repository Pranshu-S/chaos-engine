package org.opensearch.chaos.plugin;

import com.carrotsearch.randomizedtesting.annotations.ThreadLeakScope;
import org.opensearch.action.index.IndexResponse;
import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.experiments.PacketDropInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.client.Client;
import org.opensearch.plugins.Plugin;
import org.opensearch.test.OpenSearchIntegTestCase;
import org.opensearch.core.xcontent.XContentParser;
import org.opensearch.common.xcontent.XContentType;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.opensearch.test.hamcrest.OpenSearchAssertions.assertAcked;

@ThreadLeakScope(ThreadLeakScope.Scope.NONE)
@OpenSearchIntegTestCase.ClusterScope(scope = OpenSearchIntegTestCase.Scope.SUITE, numDataNodes = 3)
public class ChaosPacketDropIT extends OpenSearchIntegTestCase {

    @Override
    protected Collection<Class<? extends Plugin>> nodePlugins() {
        return Collections.singletonList(ChaosPlugin.class);
    }

    public void testPacketDropInjection() throws Exception {
        assertAcked(prepareCreate("test-index").setSettings(
            org.opensearch.common.settings.Settings.builder()
                .put("index.number_of_shards", 2)
                .put("index.number_of_replicas", 1)
        ));
        ensureGreen();
        
        Client client = client();

        long now = System.currentTimeMillis();
        PacketDropInjection experiment = new PacketDropInjection(0.5, true, false);
        
        XContentParser parser = XContentType.JSON.xContent().createParser(
            null, null, "{\"type\":\"action\",\"allow_globs\":[\"indices:data/write/*\"]}"
        );
        parser.nextToken();
        ActionScope scope = new ActionScope(parser);

        var putResponse = client.execute(
            org.opensearch.chaos.transport.PutChaosRuleAction.INSTANCE,
            new org.opensearch.chaos.transport.PutChaosRuleRequest(now, now, now + 60000, experiment, List.of(scope))
        ).get(10, TimeUnit.SECONDS);

        int successCount = 0;
        int failureCount = 0;

        for (int i = 0; i < 10; i++) {
            try {
                client.prepareIndex("test-index").setSource("field", "value" + i).get();
                successCount++;
            } catch (Exception e) {
                failureCount++;
            }
        }

        assertTrue("Expected some packet drops", failureCount > 0 || successCount < 10);

        var deleteResponse = client.execute(org.opensearch.chaos.transport.DeleteChaosRuleAction.INSTANCE, new org.opensearch.chaos.transport.DeleteChaosRuleRequest(putResponse.getId())).get();
        assertTrue(deleteResponse.isAcknowledged());
    }

    public void testForceStopChaos() throws Exception {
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
            null, null, "{\"type\":\"action\",\"allow_globs\":[\"*\"]}"
        );
        parser.nextToken();
        ActionScope scope = new ActionScope(parser);

        var putResponse = client.execute(
            org.opensearch.chaos.transport.PutChaosRuleAction.INSTANCE,
            new org.opensearch.chaos.transport.PutChaosRuleRequest(now, now, now + 300000, experiment, List.of(scope))
        ).get(10, TimeUnit.SECONDS);

        client.admin().cluster().prepareHealth().execute().actionGet();

        long start = System.currentTimeMillis();
        IndexResponse response = client.prepareIndex("test-index").setSource("field", "value").get();
        long withChaos = System.currentTimeMillis() - start;

        assertTrue("Expected latency with chaos active", withChaos >= 500);

        var deleteResponse = client.execute(org.opensearch.chaos.transport.DeleteChaosRuleAction.INSTANCE, new org.opensearch.chaos.transport.DeleteChaosRuleRequest(putResponse.getId())).get();
        assertTrue(deleteResponse.isAcknowledged());
    }
}
