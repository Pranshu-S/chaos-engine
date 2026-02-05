package org.opensearch.chaos.plugin;

import com.carrotsearch.randomizedtesting.annotations.ThreadLeakScope;
import org.opensearch.action.index.IndexResponse;
import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.transport.*;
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
@OpenSearchIntegTestCase.ClusterScope(scope = OpenSearchIntegTestCase.Scope.SUITE, numDataNodes = 2)

public class RuleExpiryIT extends OpenSearchIntegTestCase {
    @Override
    protected Collection<Class<? extends Plugin>> nodePlugins() {
        return Collections.singletonList(ChaosPlugin.class);
    }
    public void testRuleExpiry() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        XContentParser parser = XContentType.JSON.xContent().createParser(
                null, null, "{\"type\":\"latency\",\"delayMs\":5000}"
        );
        parser.nextToken();
        LatencyInjection latency = new LatencyInjection(parser);
        parser = XContentType.JSON.xContent().createParser(
                null, null, "{\"type\":\"action\",\"allow_globs\":[\"indices:data/write/index\"]}"
        );
        parser.nextToken();
        ActionScope actionScope = new ActionScope(parser);

        long now = System.currentTimeMillis();

        PutChaosRuleRequest request = new PutChaosRuleRequest(
                now,
                now,
                now + TimeUnit.SECONDS.toMillis(10),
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