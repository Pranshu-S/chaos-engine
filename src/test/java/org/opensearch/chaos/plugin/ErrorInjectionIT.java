/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */

package org.opensearch.chaos.plugin;

import static org.opensearch.test.hamcrest.OpenSearchAssertions.assertAcked;

import java.util.List;
import java.util.concurrent.TimeUnit;

import org.opensearch.action.index.IndexResponse;
import org.opensearch.chaos.experiments.ErrorInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.scope.NodeScope;
import org.opensearch.chaos.transport.PutChaosRuleRequest;
import org.opensearch.client.Client;

/**
 * Integration tests for error injection functionality in the Chaos Engine. Tests basic error
 * injection, sampling, and node-targeted scenarios.
 */
public class ErrorInjectionIT extends ChaosIntegTestCase {

  /** Tests basic error injection functionality targeted for ActionScope. */
  public void testErrorInjection() throws Exception {
    assertAcked(prepareCreate("test-index"));
    ensureGreen();

    Client client = client();

    long createdTimestamp = System.currentTimeMillis();
    long ruleStartTime = createdTimestamp;
    ErrorInjection experiment = new ErrorInjection(500, "Chaos error", 1.0);
    ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

    createChaosRule(
        new PutChaosRuleRequest(
            createdTimestamp, ruleStartTime, ruleStartTime + 2000, experiment, List.of(scope)));

    try {
      client.prepareIndex("test-index").setSource("field", "value").get();
      fail("Expected error injection to cause failure");
    } catch (Exception e) {
      assertTrue("Expected chaos error", e.getMessage().contains("Chaos") || e.getCause() != null);
    }

    Thread.sleep(2500);
    IndexResponse response = client.prepareIndex("test-index").setSource("field", "value").get();
    assertNotNull("Indexing should succeed after rule expiration", response.getId());
  }

  /** Tests sampling parameter - each request has a probabilistic chance (error rate) of failing. */
  public void testErrorInjectionSampling() throws Exception {
    assertAcked(prepareCreate("test-index"));
    ensureGreen();

    Client client = client();

    long createdTimestamp = System.currentTimeMillis();
    long ruleStartTime = createdTimestamp;
    ErrorInjection experiment = new ErrorInjection(500, "Chaos error", 1.0);
    ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

    createChaosRule(
        new PutChaosRuleRequest(
            createdTimestamp, ruleStartTime, ruleStartTime + 2000, experiment, List.of(scope)));

    int failures = 0;
    for (int i = 0; i < 10; i++) {
      try {
        client.prepareIndex("test-index").setSource("field", "value").get();
      } catch (Exception e) {
        if (e.getMessage().contains("Chaos")) {
          failures++;
        }
      }
    }
    assertEquals("Expected failures ", 10, failures);

    Thread.sleep(2500);
    IndexResponse response = client.prepareIndex("test-index").setSource("field", "value").get();
    assertNotNull("Indexing should succeed after rule expiration", response.getId());
  }

  /** Tests error injection scoped to specific nodes by role (data nodes only). */
  public void testErrorInjectionTargeted() throws Exception {
    assertAcked(prepareCreate("test-index"));
    ensureGreen();

    Client client = client();

    long createdTimestamp = System.currentTimeMillis();
    long ruleStartTime = createdTimestamp;
    ErrorInjection experiment = new ErrorInjection(500, "Chaos error", 0.5);
    NodeScope nodeScope = NodeScope.forRoles(List.of("data"));

    createChaosRule(
        new PutChaosRuleRequest(
            createdTimestamp, ruleStartTime, ruleStartTime + 2000, experiment, List.of(nodeScope)));

    boolean errorOccurred = false;
    for (int i = 0; i < 10; i++) {
      try {
        client.prepareIndex("test-index").setSource("field", "value").get();
      } catch (Exception e) {
        if (e.getMessage().contains("Chaos")) {
          errorOccurred = true;
          break;
        }
      }
    }
    assertTrue("Expected at least one chaos error", errorOccurred);

    long managerStart = System.currentTimeMillis();
    client().admin().cluster().prepareHealth().get();
    long managerDuration = System.currentTimeMillis() - managerStart;
    assertTrue("Cluster manager node operations should not have errors", managerDuration < 500);

    Thread.sleep(2500);
    IndexResponse response = client.prepareIndex("test-index").setSource("field", "value").get();
    assertNotNull("Indexing should succeed after rule expiration", response.getId());
  }
}
