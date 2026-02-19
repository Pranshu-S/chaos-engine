/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.chaos.plugin;

import com.carrotsearch.randomizedtesting.annotations.ThreadLeakScope;
import org.opensearch.chaos.experiments.PacketDropInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.transport.client.Client;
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

/**
 * Integration tests for packet drop injection functionality in the Chaos Engine.
 * Tests network packet loss simulation to verify system resilience under unreliable network conditions.
 */
@ThreadLeakScope(ThreadLeakScope.Scope.NONE)
@OpenSearchIntegTestCase.ClusterScope(scope = OpenSearchIntegTestCase.Scope.SUITE, numDataNodes = 5)
public class PacketDropIT extends OpenSearchIntegTestCase {
    
    private static final Logger log = LogManager.getLogger(PacketDropIT.class);
    
    /**
     * Configures node roles for the test cluster.
     * First 3 nodes are cluster_manager only, last 2 are data only.
     */
    @Override
    protected Settings nodeSettings(int nodeOrdinal) {
        if (nodeOrdinal < 3) {
            // First 3 nodes: cluster_manager only
            return Settings.builder()
                    .put(super.nodeSettings(nodeOrdinal))
                    .put("node.roles", "cluster_manager")
                    .build();
        } else {
            // Last 2 nodes: data only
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

    /**
     * Tests packet drop injection with 50% drop rate on write requests.
     * Verifies that some requests fail due to simulated packet loss.
     */
    public void testPacketDropInjection() throws Exception {
        log.info("=== Creating index, data nodes available: {}", 
            client().admin().cluster().prepareNodesInfo().get().getNodes().size());
        
        assertAcked(prepareCreate("test-index").setSettings(
                Settings.builder()
                        .put("index.number_of_shards", 2)
                        .put("index.number_of_replicas", 0)
        ));
        
        log.info("Cluster health before ensureGreen: {}", 
            client().admin().cluster().prepareHealth("test-index").get());
        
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
