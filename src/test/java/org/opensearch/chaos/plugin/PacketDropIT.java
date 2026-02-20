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
import org.opensearch.chaos.transport.DeleteChaosRuleAction;
import org.opensearch.chaos.transport.DeleteChaosRuleRequest;
import org.opensearch.chaos.transport.PutChaosRuleAction;
import org.opensearch.chaos.transport.PutChaosRuleRequest;
import org.opensearch.chaos.transport.PutChaosRuleResponse;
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

/**
 * Integration tests for packet drop injection functionality in the Chaos Engine.
 * Tests network packet loss simulation to verify system resilience under unreliable network conditions.
 */

public class PacketDropIT extends ChaosIntegTestCase {

    @Override
    protected Collection<Class<? extends Plugin>> nodePlugins() {
        return Collections.singletonList(ChaosPlugin.class);
    }

    /**
     * Tests packet drop injection with 50% drop rate on write requests.
     * Verifies that some requests fail due to simulated packet loss.
     */
    public void testPacketDropInjection() throws Exception {
        ensureGreen();

        Client client = client();

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = createdTimestamp;

        PacketDropInjection experiment = new PacketDropInjection(0.5, true, false);
        ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

        PutChaosRuleResponse response = client.execute(
                PutChaosRuleAction.INSTANCE,
                new PutChaosRuleRequest(createdTimestamp, ruleStartTime, ruleStartTime + 60000, experiment, List.of(scope))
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
                DeleteChaosRuleAction.INSTANCE,
                new DeleteChaosRuleRequest(response.getId())
        ).get();
        assertTrue("Expected some failures, got success=" + successCount + ", failures=" + failureCount,
                failureCount > 0);
    }
}
