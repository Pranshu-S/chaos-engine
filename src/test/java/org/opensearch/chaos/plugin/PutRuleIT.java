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
public class PutRuleIT extends OpenSearchIntegTestCase {
    @Override
    protected Collection<Class<? extends Plugin>> nodePlugins() {
        return Collections.singletonList(ChaosPlugin.class);
    }

    public void testPutRule() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        XContentParser parser = XContentType.JSON.xContent().createParser(
                null, null, "{\"type\":\"latency\",\"delayMs\":5000}"
        );
        parser.nextToken();
        LatencyInjection experiment = new LatencyInjection(parser);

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
                experiment,
                List.of(scope)
        );

        Client client = client();
        PutChaosRuleResponse response = client.execute(PutChaosRuleAction.INSTANCE, request).get();
        assertNotNull("PutChaosRuleResponse should not be null", response);

        String ruleId = String.valueOf(now);
        DeleteChaosRuleRequest deleteRequest = new DeleteChaosRuleRequest(ruleId);
        client.execute(DeleteChaosRuleAction.INSTANCE, deleteRequest).get();
    }
}
