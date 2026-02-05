package org.opensearch.chaos.plugin;

import com.carrotsearch.randomizedtesting.annotations.ThreadLeakScope;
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

public class SchedulingRuleIT extends OpenSearchIntegTestCase {
    @Override
    protected Collection<Class<? extends Plugin>> nodePlugins() {
        return Collections.singletonList(ChaosPlugin.class);
    }

    public void testSchedulingRule() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        XContentParser parser = XContentType.JSON.xContent().createParser(
                null, null, "{\"type\":\"latency\",\"delayMs\":500}"
        );
        parser.nextToken();
        LatencyInjection latency = new LatencyInjection(parser);
        parser = XContentType.JSON.xContent().createParser(
                null, null, "{\"type\":\"action\",\"allow_globs\":[\"indices:data/write/*\"]}"
        );
        parser.nextToken();
        ActionScope actionScope = new ActionScope(parser);

        long now = System.currentTimeMillis();

        PutChaosRuleRequest request = new PutChaosRuleRequest(
                now,
                now + TimeUnit.SECONDS.toMillis(2),
                now + TimeUnit.SECONDS.toMillis(15),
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