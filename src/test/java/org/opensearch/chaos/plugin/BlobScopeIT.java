package org.opensearch.chaos.plugin;

import org.opensearch.chaos.blob.BlobScope;
import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.transport.PutChaosRuleAction;
import org.opensearch.chaos.transport.PutChaosRuleRequest;

import java.util.List;

public class BlobScopeIT extends ChaosIntegTestCase {
    public void testBlobScopeTarget() {
        BlobScope scope = new BlobScope(null, null);
        LatencyInjection experiment = new LatencyInjection(500L, null, null, null);
        PutChaosRuleRequest request = new PutChaosRuleRequest(System.currentTimeMillis(), System.currentTimeMillis(), System.currentTimeMillis() + 5000, experiment, List.of(scope), "blob");
        client().execute(PutChaosRuleAction.INSTANCE, request).actionGet();
        long start = System.currentTimeMillis();
        client().admin().cluster().prepareHealth().get();
        long duration = System.currentTimeMillis() - start;
        assertTrue(duration < 500);
        request = new PutChaosRuleRequest(System.currentTimeMillis(), System.currentTimeMillis(), System.currentTimeMillis() + 5000, experiment, List.of(scope), "transport");
        client().execute(PutChaosRuleAction.INSTANCE, request).actionGet();
        start = System.currentTimeMillis();
        client().admin().cluster().prepareHealth().get();
        duration = System.currentTimeMillis() - start;
        assertTrue(duration > 500);
    }
}
