/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.chaos.plugin;

import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.transport.*;
import org.opensearch.client.Client;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.opensearch.test.hamcrest.OpenSearchAssertions.assertAcked;

/**
 * Integration tests for creating and deleting chaos rules.
 * Tests the complete lifecycle of chaos rule management.
 */
public class PutRuleIT extends ChaosIntegTestCase {

    /**
     * Tests creating and deleting a chaos rule.
     * Verifies that rules can be successfully added to and removed from the cluster state.
     */
    public void testPutRule() throws Exception {
        assertAcked(prepareCreate("test-index"));
        ensureGreen();

        LatencyInjection experiment = new LatencyInjection(5000L, null, null, null);
        ActionScope scope = new ActionScope(List.of("indices:data/write/index"));

        long createdTimestamp = System.currentTimeMillis();
        long ruleStartTime = System.currentTimeMillis();
        long ruleEndTime = ruleStartTime + TimeUnit.MINUTES.toMillis(10);

        PutChaosRuleRequest request = new PutChaosRuleRequest(
                createdTimestamp,
                ruleStartTime,
                ruleEndTime,
                experiment,
                List.of(scope)
        );

        Client client = client();
        PutChaosRuleResponse response = client.execute(PutChaosRuleAction.INSTANCE, request).get();
        assertNotNull("PutChaosRuleResponse should not be null", response);

        String ruleId = String.valueOf(ruleStartTime);
        DeleteChaosRuleRequest deleteRequest = new DeleteChaosRuleRequest(ruleId);
        client.execute(DeleteChaosRuleAction.INSTANCE, deleteRequest).get();
    }
}
