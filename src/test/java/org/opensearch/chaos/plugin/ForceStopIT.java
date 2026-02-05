package org.opensearch.chaos.plugin;

import com.carrotsearch.randomizedtesting.annotations.ThreadLeakScope;
import org.opensearch.action.index.IndexResponse;
import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.transport.PutChaosRuleAction;
import org.opensearch.chaos.transport.PutChaosRuleRequest;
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
public class ForceStopIT extends OpenSearchIntegTestCase {
    @Override
    protected Collection<Class<? extends Plugin>> nodePlugins() {
        return Collections.singleton(ChaosPlugin.class);
    }

    public void testForceStop() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        LatencyInjection experiment = new LatencyInjection(500, null, null, null);

        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        long ruleStartTime = System.currentTimeMillis();
        long ruleEndTime = ruleStartTime + TimeUnit.MINUTES.toMillis(10);

        PutChaosRuleRequest request = new PutChaosRuleRequest(
                ruleStartTime,
                ruleStartTime,
                ruleEndTime,
                experiment,
                List.of(scope)
        );
        Client client = client();
        client.execute(PutChaosRuleAction.INSTANCE, request).get();
        getRestClient().performRequest(new org.opensearch.client.Request("POST", "/_chaos/force_stop"));

        long start = System.currentTimeMillis();
        IndexResponse response = client.prepareIndex("test-index").setSource("field", "value").get();
        long duration = System.currentTimeMillis() - start;

        assertTrue("Indexing should be fast after force stop", duration < 1000);
        assertNotNull(response);
    }
}
