package org.opensearch.chaos.plugin;

import static org.opensearch.test.hamcrest.OpenSearchAssertions.assertAcked;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.opensearch.action.index.IndexResponse;
import org.opensearch.chaos.experiments.ErrorInjection;
import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.client.Client;
import org.opensearch.common.xcontent.XContentType;
import org.opensearch.core.xcontent.XContentParser;
import org.opensearch.plugins.Plugin;
import org.opensearch.test.OpenSearchIntegTestCase;

import com.carrotsearch.randomizedtesting.annotations.ThreadLeakScope;

@ThreadLeakScope(ThreadLeakScope.Scope.NONE)
@OpenSearchIntegTestCase.ClusterScope(scope = OpenSearchIntegTestCase.Scope.SUITE, numDataNodes = 2)
public class ChaosEngineIT extends OpenSearchIntegTestCase {

    @Override
    protected Collection<Class<? extends Plugin>> nodePlugins() {
        return Collections.singletonList(ChaosPlugin.class);
    }

    public void testLatencyInjection() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long now = System.currentTimeMillis();
        XContentParser parser =
                XContentType.JSON
                        .xContent()
                        .createParser(null, null, "{\"type\":\"latency\",\"delayMs\":500}");
        parser.nextToken();
        LatencyInjection experiment = new LatencyInjection(parser);

        parser =
                XContentType.JSON
                        .xContent()
                        .createParser(
                                null,
                                null,
                                "{\"type\":\"action\",\"allow_globs\":[\"indices:data/write/*\"]}");
        parser.nextToken();
        ActionScope scope = new ActionScope(parser);

        client.execute(
                        org.opensearch.chaos.transport.PutChaosRuleAction.INSTANCE,
                        new org.opensearch.chaos.transport.PutChaosRuleRequest(
                                now, now, now + 60000, experiment, List.of(scope)))
                .get(10, TimeUnit.SECONDS);

        long start = System.currentTimeMillis();
        IndexResponse response =
                client.prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - start;

        assertTrue("Expected latency injection", duration >= 500);
        assertNotNull(response.getId());
    }

    public void testErrorInjection() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long now = System.currentTimeMillis();
        ErrorInjection experiment = new ErrorInjection(500, "Chaos error", 1.0);

        XContentParser parser =
                XContentType.JSON
                        .xContent()
                        .createParser(
                                null,
                                null,
                                "{\"type\":\"action\",\"allow_globs\":[\"indices:data/write/*\"]}");
        parser.nextToken();
        ActionScope scope = new ActionScope(parser);

        client.execute(
                        org.opensearch.chaos.transport.PutChaosRuleAction.INSTANCE,
                        new org.opensearch.chaos.transport.PutChaosRuleRequest(
                                now, now, now + 60000, experiment, List.of(scope)))
                .get(10, TimeUnit.SECONDS);

        try {
            client.prepareIndex("test-index").setSource("field", "value").get();
            fail("Expected error injection to cause failure");
        } catch (Exception e) {
            assertTrue(
                    "Expected chaos error",
                    e.getMessage().contains("Chaos") || e.getCause() != null);
        }
    }
}
