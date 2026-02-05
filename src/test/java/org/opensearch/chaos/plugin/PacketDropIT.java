package org.opensearch.chaos.plugin;

import com.carrotsearch.randomizedtesting.annotations.ThreadLeakScope;
import org.opensearch.action.index.IndexResponse;
import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.experiments.PacketDropInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.transport.PutChaosRuleAction;
import org.opensearch.client.Client;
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
@OpenSearchIntegTestCase.ClusterScope(scope = OpenSearchIntegTestCase.Scope.SUITE, numDataNodes = 2)
public class PacketDropIT extends OpenSearchIntegTestCase {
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
        //ensureGreen();

        Client client = client();

        long now = System.currentTimeMillis();

        XContentParser expParser = XContentType.JSON.xContent().createParser(
                null, null, "{\"type\":\"packet_drop\",\"dropRate\":0.5,\"dropRequests\":true,\"dropResponses\":false}"
        );
        expParser.nextToken();
        PacketDropInjection experiment = new PacketDropInjection(expParser);


        XContentParser parser = XContentType.JSON.xContent().createParser(
                null, null, "{\"type\":\"action\",\"allow_globs\":[\"indices:data/write/*\"]}"
        );
        parser.nextToken();
        ActionScope scope = new ActionScope(parser);

        org.opensearch.chaos.transport.PutChaosRuleResponse response = client.execute(
                org.opensearch.chaos.transport.PutChaosRuleAction.INSTANCE,
                new org.opensearch.chaos.transport.PutChaosRuleRequest(now, now, now + 60000, experiment, List.of(scope))
        ).get(10, TimeUnit.SECONDS);

        int successCount = 0;
        int failureCount = 0;

        for(int i = 0; i < 20; i++) {
            try {
                client.prepareIndex("test-index").setId(String.valueOf(i)).setSource("field", "value" + i).get();
                successCount++;
            } catch(Exception e) {
                failureCount++;
            }
        }

        client.execute(
                org.opensearch.chaos.transport.DeleteChaosRuleAction.INSTANCE,
                new org.opensearch.chaos.transport.DeleteChaosRuleRequest(response.getId())
        ).get();
        assertTrue("Expected some Packet Drops", failureCount > 0 || successCount < 10);
    }
}
