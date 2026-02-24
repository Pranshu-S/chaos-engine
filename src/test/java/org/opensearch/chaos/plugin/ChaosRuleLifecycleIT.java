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
import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.state.ChaosMetadata;
import org.opensearch.chaos.state.ChaosRule;
import org.opensearch.chaos.transport.DeleteChaosRuleAction;
import org.opensearch.chaos.transport.DeleteChaosRuleRequest;
import org.opensearch.chaos.transport.DeleteChaosRuleResponse;
import org.opensearch.chaos.transport.PutChaosRuleRequest;
import org.opensearch.chaos.transport.PutChaosRuleResponse;
import org.opensearch.client.Client;
import org.opensearch.cluster.ClusterState;

/**
 * Integration tests for chaos rule lifecycle management. Tests creating, deleting, expiring, and
 * force stopping chaos rules.
 */
public class ChaosRuleLifecycleIT extends ChaosIntegTestCase {

  /**
   * Tests creating a chaos rule and verifying cluster state. Verifies that rules are properly
   * stored in cluster metadata with correct properties.
   */
  public void testPutRule() throws Exception {
    assertAcked(prepareCreate("test-index"));
    ensureGreen();

    LatencyInjection experiment = new LatencyInjection(500L, null, null, null);
    ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

    long createdTimestamp = System.currentTimeMillis();
    long ruleStartTime = createdTimestamp;
    long ruleEndTime = ruleStartTime + TimeUnit.SECONDS.toMillis(10);

    PutChaosRuleRequest request =
        new PutChaosRuleRequest(
            createdTimestamp, ruleStartTime, ruleEndTime, experiment, List.of(scope));

    Client client = client();
    PutChaosRuleResponse response = createChaosRule(request);

    ClusterState state =
        client.admin().cluster().prepareState().clear().setMetadata(true).get().getState();
    ChaosMetadata meta = ChaosMetadata.get(state);
    assertNotNull("ChaosMetadata should exist", meta);

    ChaosRule rule =
        meta.getRules().stream()
            .filter(r -> r.getId().equals(response.getId()))
            .findFirst()
            .orElse(null);
    assertNotNull("Rule should exist in cluster state", rule);
    assertEquals(ruleStartTime, rule.getStartTimestamp());
    assertEquals(ruleEndTime, rule.getEndTimestamp());
    assertTrue("Rule should be active", rule.isActive());
    assertNotNull("Experiment should not be null", rule.getExperiment());
    assertFalse("Scopes should not be empty", rule.getScopes().isEmpty());

    long startTime = System.currentTimeMillis();
    client.prepareIndex("test-index").setSource("field", "value").get();
    long duration = System.currentTimeMillis() - startTime;

    assertTrue(
        "Indexing should take at least 500 milliseconds due to latency injection", duration >= 500);
  }

  /**
   * Tests creating and deleting a chaos rule. Verifies that rules can be successfully added to and
   * removed from the cluster state.
   */
  public void testPutAndDeleteRule() throws Exception {
    assertAcked(prepareCreate("test-index"));
    ensureGreen();

    LatencyInjection experiment = new LatencyInjection(500L, null, null, null);
    ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

    long createdTimestamp = System.currentTimeMillis();
    long ruleStartTime = createdTimestamp;
    long ruleEndTime = ruleStartTime + TimeUnit.SECONDS.toMillis(2);

    PutChaosRuleRequest request =
        new PutChaosRuleRequest(
            createdTimestamp, ruleStartTime, ruleEndTime, experiment, List.of(scope));

    Client client = client();
    createChaosRule(request);

    long startTime = System.currentTimeMillis();
    client.prepareIndex("test-index").setSource("field", "value").get();
    long duration = System.currentTimeMillis() - startTime;

    assertTrue(
        "Indexing should take at least 500 milliseconds due to latency injection", duration >= 500);

    Thread.sleep(2500);

    startTime = System.currentTimeMillis();
    client.prepareIndex("test-index").setSource("field", "value").get();
    duration = System.currentTimeMillis() - startTime;
    assertTrue("Should be fast after rule expiration", duration < 500);
  }

  /**
   * Tests that active chaos rules cannot be deleted before expiration. Verifies deletion protection
   * during the rule's active period, then confirms successful deletion after the rule expires.
   */
  public void testDeleteOngoingActive() throws Exception {
    assertAcked(prepareCreate("test-index"));
    ensureGreen();

    LatencyInjection latency = new LatencyInjection(500L, null, null, null);
    ActionScope actionScope = new ActionScope(List.of("indices:data/write/*"));

    Client client = client();
    long ruleCreationTime = System.currentTimeMillis();
    long ruleStartTime = ruleCreationTime;
    long ruleEndTime = ruleCreationTime + TimeUnit.SECONDS.toMillis(2);
    PutChaosRuleRequest request =
        new PutChaosRuleRequest(
            ruleCreationTime, ruleStartTime, ruleEndTime, latency, List.of(actionScope));
    PutChaosRuleResponse response = createChaosRule(request);

    DeleteChaosRuleResponse deleteAttempt =
        client
            .execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(response.getId()))
            .get();
    assertFalse("Active rule should not be deleted", deleteAttempt.isAcknowledged());

    Thread.sleep(2500);
    long currentTime = System.currentTimeMillis();
    IndexResponse indexResponse = client.prepareIndex("test-index").setSource("key", "value").get();
    long duration = System.currentTimeMillis() - currentTime;
    assertTrue("Rule should be fast after expiration", duration < 500);

    DeleteChaosRuleResponse deleteResponse =
        client
            .execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(response.getId()))
            .get();
    assertTrue("Rule should be deleted after expiration", deleteResponse.isAcknowledged());
  }

  /**
   * Tests automatic rule expiration based on endTimestamp. Verifies that latency injection is
   * active during the rule's lifetime, then automatically stops after the rule expires.
   */
  public void testRuleExpiry() throws Exception {
    assertAcked(prepareCreate("test-index"));
    ensureGreen();

    LatencyInjection latency = new LatencyInjection(500L, null, null, null);
    ActionScope actionScope = new ActionScope(List.of("indices:data/write/*"));

    long createdTimestamp = System.currentTimeMillis();
    long ruleStartTime = createdTimestamp;
    long ruleEndTime = ruleStartTime + TimeUnit.SECONDS.toMillis(2);

    PutChaosRuleRequest request =
        new PutChaosRuleRequest(
            createdTimestamp, ruleStartTime, ruleEndTime, latency, List.of(actionScope));

    Client client = client();
    PutChaosRuleResponse response = createChaosRule(request);

    long now = System.currentTimeMillis();
    IndexResponse indexResponse =
        client.prepareIndex("test-index").setSource("field", "value").get();
    long duration = System.currentTimeMillis() - now;
    assertNotNull(indexResponse);
    assertTrue(
        "Request should have taken more than 500ms due to latency injection, and took "
            + duration
            + "ms",
        duration > 500);

    Thread.sleep(2000);

    long fastStart = System.currentTimeMillis();
    client.prepareIndex("test-index").setSource("field", "value").get();
    duration = System.currentTimeMillis() - fastStart;
    assertTrue(
        "Request should have taken less than 500ms, and took " + duration + "ms", duration < 500);

    DeleteChaosRuleResponse deleteResponse =
        client
            .execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(response.getId()))
            .get();
    assertTrue("Rule should be deleted", deleteResponse.isAcknowledged());
  }

  /**
   * Tests scheduled rule activation with future start time. Verifies that chaos experiments remain
   * inactive before the scheduled start time, then automatically activate when the start time is
   * reached.
   */
  public void testSchedulingRule() throws Exception {
    assertAcked(prepareCreate("test-index"));
    ensureGreen();

    LatencyInjection latency = new LatencyInjection(500L, null, null, null);
    ActionScope actionScope = new ActionScope(List.of("indices:data/write/*"));

    long ruleCreationTime = System.currentTimeMillis();
    long ruleStartTime = ruleCreationTime + TimeUnit.MILLISECONDS.toMillis(500);
    long ruleEndTime = ruleCreationTime + TimeUnit.SECONDS.toMillis(2);

    PutChaosRuleRequest request =
        new PutChaosRuleRequest(
            ruleCreationTime, ruleStartTime, ruleEndTime, latency, List.of(actionScope));

    Client client = client();
    PutChaosRuleResponse response = createChaosRule(request);

    long start = System.currentTimeMillis();
    client.prepareIndex("test-index").setSource("field", "value").get();
    long duration = System.currentTimeMillis() - start;
    assertTrue("Should be fast before scheduled start", duration < 500);

    Thread.sleep(700);

    start = System.currentTimeMillis();
    client.prepareIndex("test-index").setSource("field", "value").get();
    duration = System.currentTimeMillis() - start;
    assertTrue(
        "Should have 500ms latency after scheduled start (actual: " + duration + "ms)",
        duration >= 400);

    Thread.sleep(2000);

    start = System.currentTimeMillis();
    client.prepareIndex("test-index").setSource("field", "value").get();
    duration = System.currentTimeMillis() - start;
    assertTrue("Should be fast again after rule expiration", duration < 500);

    DeleteChaosRuleResponse deleteResponse =
        client
            .execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(response.getId()))
            .get();
    assertTrue("Rule should be deleted", deleteResponse.isAcknowledged());
  }

  /**
   * Tests force stop functionality - immediately disables all chaos experiments. Verifies that
   * active latency injection is bypassed after force stop is triggered.
   */
  public void testForceStop() throws Exception {
    assertAcked(prepareCreate("test-index"));
    ensureGreen();

    LatencyInjection experiment = new LatencyInjection(500, null, null, null);

    ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

    long createdTimestamp = System.currentTimeMillis();
    long ruleStartTime = createdTimestamp;
    long ruleEndTime = ruleStartTime + TimeUnit.SECONDS.toMillis(10);

    PutChaosRuleRequest request =
        new PutChaosRuleRequest(
            createdTimestamp, ruleStartTime, ruleEndTime, experiment, List.of(scope));
    Client client = client();
    PutChaosRuleResponse response = createChaosRule(request);

    long startBefore = System.currentTimeMillis();
    client.prepareIndex("test-index").setSource("field", "value1").get();
    long durationBefore = System.currentTimeMillis() - startBefore;
    assertTrue("Latency should be applied before force stop", durationBefore >= 500);

    for (int i = 0; i < 5; i++) {
      getRestClient()
          .performRequest(new org.opensearch.client.Request("POST", "/_chaos/force_stop"));
    }
    Thread.sleep(2000);

    long startAfter = System.currentTimeMillis();
    IndexResponse indexResponse =
        client.prepareIndex("test-index").setSource("field", "value2").get();
    long durationAfter = System.currentTimeMillis() - startAfter;

    assertTrue("Indexing should be fast after force stop", durationAfter < 500);
    assertNotNull(indexResponse);

    DeleteChaosRuleResponse deleteResponse =
        client
            .execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(response.getId()))
            .get();
    assertTrue("Rule should be deleted", deleteResponse.isAcknowledged());
  }

  /**
   * Tests deleting an active chaos rule. Verifies that after deletion, the chaos experiment is
   * immediately deactivated and requests proceed without the injected behavior.
   */
  public void testDeleteRules() throws Exception {
    assertAcked(prepareCreate("test-index"));
    ensureGreen();

    LatencyInjection latency = new LatencyInjection(500L, null, null, null);
    ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

    long createdTimestamp = System.currentTimeMillis();
    long ruleStartTime = createdTimestamp + TimeUnit.SECONDS.toMillis(5);
    long ruleEndTime = createdTimestamp + TimeUnit.SECONDS.toMillis(10);

    PutChaosRuleRequest request =
        new PutChaosRuleRequest(
            createdTimestamp, ruleStartTime, ruleEndTime, latency, List.of(scope));
    PutChaosRuleResponse response = createChaosRule(request);

    String ruleId = response.getId();

    DeleteChaosRuleResponse deleteResponse =
        client().execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(ruleId)).get();
    assertTrue("Rule should be deleted", deleteResponse.isAcknowledged());

    Thread.sleep(5000);

    long startTime = System.currentTimeMillis();
    IndexResponse index = client().prepareIndex("test-index").setSource("field", "value").get();
    long duration = System.currentTimeMillis() - startTime;
    assertTrue("Expected latency less than 500ms", duration < 500);

    ensureGreen();
  }

  /** Tests deleting a rule that does not exist. Verifies that the response is not acknowledged. */
  public void testDeleteNonExistentRule() throws Exception {
    DeleteChaosRuleResponse response =
        client()
            .execute(
                DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest("non-existent-rule-id"))
            .get();
    assertFalse("Deleting non-existent rule should not be acknowledged", response.isAcknowledged());
  }

  /**
   * Tests deleting a rule that has already expired. Verifies that expired rules can be successfully
   * removed from cluster state.
   */
  public void testDeleteExpiredRule() throws Exception {
    LatencyInjection latency = new LatencyInjection(500L, null, null, null);
    ActionScope scope = new ActionScope(List.of("indices:data/write/*"));

    long past = System.currentTimeMillis() - TimeUnit.SECONDS.toMillis(20);
    PutChaosRuleRequest request =
        new PutChaosRuleRequest(
            past, past, past + TimeUnit.SECONDS.toMillis(5), latency, List.of(scope));
    PutChaosRuleResponse response = createChaosRule(request);

    String ruleId = response.getId();

    DeleteChaosRuleResponse deleteResponse =
        client()
            .execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(response.getId()))
            .get();
    assertTrue("Deleting an expired rule should be acknowledged", deleteResponse.isAcknowledged());
  }
}
