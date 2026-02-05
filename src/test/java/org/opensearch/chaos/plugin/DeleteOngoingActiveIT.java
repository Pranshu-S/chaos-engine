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

public class DeleteOngoingActiveIT extends OpenSearchIntegTestCase {
    @Override
    protected Collection<Class<? extends Plugin>> nodePlugins() {
        return Collections.singletonList(ChaosPlugin.class);
    }
    public void testDeleteOngoingActive() throws Exception {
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

        Client client = client();
        long now = System.currentTimeMillis();
        long start = now + TimeUnit.SECONDS.toMillis(2);
        long end = now + TimeUnit.SECONDS.toMillis(10);
        PutChaosRuleRequest request = new PutChaosRuleRequest(
                now,
                start,
                end,
                latency,
                List.of(actionScope)
        );
        PutChaosRuleResponse response = client.execute(PutChaosRuleAction.INSTANCE, request).get();

        long startTime = System.currentTimeMillis();

        while (System.currentTimeMillis() - startTime < 2000) {
            Thread.sleep(100);
        }

        while (System.currentTimeMillis() - startTime < 10000) {
            DeleteChaosRuleResponse deleteAttempt = client.execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(response.getId())).get();
            assertFalse("Active rule should not be deleted", deleteAttempt.isAcknowledged());
            Thread.sleep(1000);
        }
        Thread.sleep(1500);
        DeleteChaosRuleResponse deleteResponse = client.execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(response.getId())).get();
        assertTrue("Rule should be deleted after expiration", deleteResponse.isAcknowledged());
    }
}