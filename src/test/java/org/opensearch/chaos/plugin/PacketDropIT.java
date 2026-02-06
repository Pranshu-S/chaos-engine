package org.opensearch.chaos.plugin;

import com.carrotsearch.randomizedtesting.annotations.ThreadLeakScope;
import org.opensearch.action.index.IndexResponse;
import org.opensearch.chaos.experiments.PacketDropInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.client.Client;
import org.opensearch.common.settings.Settings;
import org.opensearch.plugins.Plugin;
import org.opensearch.test.OpenSearchIntegTestCase;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.opensearch.test.hamcrest.OpenSearchAssertions.assertAcked;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@ThreadLeakScope(ThreadLeakScope.Scope.NONE)
@OpenSearchIntegTestCase.ClusterScope(scope = OpenSearchIntegTestCase.Scope.SUITE, numDataNodes = 5)
public class PacketDropIT extends OpenSearchIntegTestCase {
    
    private static final Logger log = LogManager.getLogger(PacketDropIT.class);
    
    @Override
    protected Settings nodeSettings(int nodeOrdinal) {
        if (nodeOrdinal < 3) {
            return Settings.builder()
                    .put(super.nodeSettings(nodeOrdinal))
                    .put("node.roles", "cluster_manager")
                    .build();
        } else {
            return Settings.builder()
                    .put(super.nodeSettings(nodeOrdinal))
                    .put("node.roles", "data")
                    .build();
        }
    }
    
    @Override
    protected Collection<Class<? extends Plugin>> nodePlugins() {
        return Collections.singletonList(ChaosPlugin.class);
    }

    public void testPacketDropInjection() throws Exception {
        assertAcked(prepareCreate("test-index").setSettings(
                Settings.builder()
                        .put("index.number_of_shards", 2)
                        .put("index.number_of_replicas", 0)
        ));
        ensureGreen();

        Client client = client();

        long now = System.currentTimeMillis();

        PacketDropInjection experiment = new PacketDropInjection(0.5, true, false);
        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        org.opensearch.chaos.transport.PutChaosRuleResponse response = client.execute(
                org.opensearch.chaos.transport.PutChaosRuleAction.INSTANCE,
                new org.opensearch.chaos.transport.PutChaosRuleRequest(now, now, now + 60000, experiment, List.of(scope))
        ).get(10, TimeUnit.SECONDS);

        int successCount = 0;
        int failureCount = 0;

        for(int i = 0; i < 20; i++) {
            try {
                client.prepareIndex("test-index").setId(String.valueOf(i)).setSource("field", "value" + i).execute().get(5, TimeUnit.SECONDS);
                successCount++;
            } catch(Exception e) {
                failureCount++;
            }
        }

        client.execute(
                org.opensearch.chaos.transport.DeleteChaosRuleAction.INSTANCE,
                new org.opensearch.chaos.transport.DeleteChaosRuleRequest(response.getId())
        ).get();
        assertTrue("Expected some failures, got success=" + successCount + ", failures=" + failureCount,
                failureCount > 0);
    }
}
