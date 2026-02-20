
package org.opensearch.chaos.plugin;

import com.carrotsearch.randomizedtesting.annotations.ThreadLeakScope;
import org.opensearch.action.index.IndexResponse;
import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.transport.DeleteChaosRuleAction;
import org.opensearch.chaos.transport.DeleteChaosRuleRequest;
import org.opensearch.chaos.transport.PutChaosRuleAction;
import org.opensearch.chaos.transport.PutChaosRuleRequest;
import org.opensearch.client.Client;
import org.opensearch.common.settings.Settings;
import org.opensearch.plugins.Plugin;
import org.opensearch.test.OpenSearchIntegTestCase;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.opensearch.test.hamcrest.OpenSearchAssertions.assertAcked;

/**
 * Integration tests for force stop functionality in the Chaos Engine.
 * Tests emergency shutdown of all active chaos experiments.
 */

public class ForceStopIT extends ChaosIntegTestCase {
    /**
     * Tests force stop functionality - immediately disables all chaos experiments.
     * Verifies that active latency injection is bypassed after force stop is triggered.
     */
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
        var putResponse = client.execute(PutChaosRuleAction.INSTANCE, request).get();

        long startBefore = System.currentTimeMillis();
        client.prepareIndex("test-index").setSource("field", "value1").get();
        long durationBefore = System.currentTimeMillis() - startBefore;
        assertTrue("Latency should be applied before force stop", durationBefore >= 500);

        org.opensearch.client.Response stopResponse = getRestClient().performRequest(new org.opensearch.client.Request("POST", "/_chaos/force_stop"));
        ensureGreen();
        assertEquals(200, stopResponse.getStatusLine().getStatusCode());

        long startAfter = System.currentTimeMillis();
        IndexResponse response = client.prepareIndex("test-index").setSource("field", "value2").get();
        long durationAfter = System.currentTimeMillis() - startAfter;

        assertTrue("Indexing should be fast after force stop", durationAfter < 500);
        assertNotNull(response);

        var deleteResponse = client.execute(org.opensearch.chaos.transport.DeleteChaosRuleAction.INSTANCE, new org.opensearch.chaos.transport.DeleteChaosRuleRequest(putResponse.getId())).get();
        assertTrue(deleteResponse.isAcknowledged());
    }
}
