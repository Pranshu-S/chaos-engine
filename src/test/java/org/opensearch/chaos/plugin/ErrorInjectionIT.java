package org.opensearch.chaos.plugin;

import com.carrotsearch.randomizedtesting.annotations.ThreadLeakScope;
import org.opensearch.action.index.IndexResponse;
import org.opensearch.chaos.experiments.ErrorInjection;
import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.scope.NodeScope;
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
public class ErrorInjectionIT extends OpenSearchIntegTestCase {
    @Override
    protected Collection<Class<? extends Plugin>> nodePlugins() {
        return Collections.singleton(ChaosPlugin.class);
    }

    public void testErrorInjection() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long now = System.currentTimeMillis();
        ErrorInjection experiment = new ErrorInjection(500, "Chaos error", 1.0);

        XContentParser parser = XContentType.JSON.xContent().createParser(
                null, null, "{\"type\":\"action\",\"allow_globs\":[\"indices:data/write/*\"]}"
        );
        parser.nextToken();
        ActionScope scope = new ActionScope(parser);

        client.execute(
                org.opensearch.chaos.transport.PutChaosRuleAction.INSTANCE,
                new org.opensearch.chaos.transport.PutChaosRuleRequest(now, now, now + 60000, experiment, List.of(scope))
        ).get(10, TimeUnit.SECONDS);

        try {
            client.prepareIndex("test-index").setSource("field", "value").get();
            fail("Expected error injection to cause failure");
        } catch (Exception e) {
            assertTrue("Expected chaos error", e.getMessage().contains("Chaos") || e.getCause() != null);
        }
    }

    public void testErrorInjectionSampling() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long now = System.currentTimeMillis();
        ErrorInjection experiment = new ErrorInjection(500, "Chaos error", 0.7);

        XContentParser parser = XContentType.JSON.xContent().createParser(
                null, null, "{\"type\":\"action\",\"allow_globs\":[\"indices:data/write/*\"]}"
        );
        parser.nextToken();
        ActionScope scope = new ActionScope(parser);

        client.execute(
                org.opensearch.chaos.transport.PutChaosRuleAction.INSTANCE,
                new org.opensearch.chaos.transport.PutChaosRuleRequest(now, now, now + 60000, experiment, List.of(scope))
        ).get(10, TimeUnit.SECONDS);

        try {
            client.prepareIndex("test-index").setSource("field", "value").get();
            fail("Expected error injection to cause failure");
        } catch (Exception e) {
            assertTrue("Expected chaos error", e.getMessage().contains("Chaos") || e.getCause() != null);
        }
    }

    public void testErrorInjectionTargeted() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        Client client = client();

        long now = System.currentTimeMillis();
        ErrorInjection experiment = new ErrorInjection(500, "Chaos error", 0.5);

        XContentParser parser = XContentType.JSON.xContent().createParser(
                null, null, "{\"type\":\"node\",\"roles\":[\"data\"]}"
        );
        parser.nextToken();
        NodeScope scope = new NodeScope(parser);

        client.execute(
                org.opensearch.chaos.transport.PutChaosRuleAction.INSTANCE,
                new org.opensearch.chaos.transport.PutChaosRuleRequest(now, now, now + 60000, experiment, List.of(scope))
        ).get(10, TimeUnit.SECONDS);

        try {
            client.prepareIndex("test-index").setSource("field", "value").get();
            fail("Expected error injection to cause failure");
        } catch (Exception e) {
            boolean foundChaosError = false;
            Throwable current = e;
            while (current != null) {
                String msg = current.getMessage();
                if (msg != null && msg.contains("Chaos")) {
                    foundChaosError = true;
                    break;
                }
                current = current.getCause();
            }
            assertTrue("Expected chaos error in exception chain", foundChaosError);
        }
    }
}
