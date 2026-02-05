package org.opensearch.chaos.plugin;

import com.carrotsearch.randomizedtesting.annotations.ThreadLeakScope;
import org.opensearch.action.index.IndexResponse;
import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.transport.*;
import org.opensearch.client.Client;
import org.opensearch.core.index.Index;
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

public class DeleteRulesIT extends OpenSearchIntegTestCase {
    @Override
    protected Collection<Class<? extends Plugin>> nodePlugins() {
        return Collections.singleton(ChaosPlugin.class);
    }

    public void testDeleteRules() throws Exception {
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
        ActionScope scope = new ActionScope(parser);

        long now = System.currentTimeMillis();

        PutChaosRuleRequest request = new PutChaosRuleRequest(
                now,
                now,
                now + TimeUnit.MINUTES.toMillis(10),
                latency,
                List.of(scope)
        );
        PutChaosRuleResponse response = client().execute(PutChaosRuleAction.INSTANCE, request).get();
        String ruleId = response.getId();
        client().execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(ruleId)).get();

        Thread.sleep(1000);

        long startTime = System.currentTimeMillis();
        IndexResponse index = client().prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - startTime;
        assertTrue("Expected latency less than 500ms", duration < 500);
    }
}