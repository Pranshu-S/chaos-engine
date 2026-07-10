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

import org.opensearch.action.admin.indices.forcemerge.ForceMergeResponse;
import org.opensearch.action.admin.indices.flush.FlushResponse;
import org.opensearch.chaos.disk.DiskScope;
import org.opensearch.chaos.experiments.ErrorInjection;
import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.state.InterceptLayer;
import org.opensearch.chaos.transport.PutChaosRuleRequest;
import org.opensearch.common.settings.Settings;
import org.opensearch.transport.client.Client;

/**
 * Integration tests for Disk/IO layer chaos injection via FilterDirectory. Tests fault injection
 * during merge, flush, fsync, and read operations.
 */
public class DiskLayerIT extends ChaosIntegTestCase {

    private static final long BASE_LATENCY_MS = 500;
    private static final long TIMING_TOLERANCE_MS = 300;
    private static final long RULE_DURATION_MS = 30000;

    @Override
    protected Settings nodeSettings(int nodeOrdinal) {
        Settings.Builder builder = Settings.builder().put(super.nodeSettings(nodeOrdinal));
        // Use chaos store type for disk-level interception
        builder.put("index.store.type", "chaos");
        return builder.build();
    }

    /** Tests latency injection during flush operations. */
    public void testDiskLatencyDuringFlush() throws Exception {
        assertAcked(
                prepareCreate("disk-flush-test")
                        .setSettings(
                                Settings.builder()
                                        .put("index.number_of_shards", 1)
                                        .put("index.number_of_replicas", 0)
                                        .put("index.store.type", "chaos")));
        ensureGreen();

        Client client = client();

        // Index some data so flush has something to write
        for (int i = 0; i < 10; i++) {
            client.prepareIndex("disk-flush-test").setSource("field", "value-" + i).get();
        }

        long now = System.currentTimeMillis();
        LatencyInjection experiment = new LatencyInjection(BASE_LATENCY_MS, null, null, null);
        DiskScope diskScope = new DiskScope(List.of("flush"));

        createChaosRule(
                new PutChaosRuleRequest(
                        now,
                        now,
                        now + RULE_DURATION_MS,
                        experiment,
                        List.of(diskScope),
                        InterceptLayer.DISK));

        // Flush should be affected by latency
        long start = System.currentTimeMillis();
        FlushResponse flushResponse =
                client.admin().indices().prepareFlush("disk-flush-test").get();
        long duration = System.currentTimeMillis() - start;

        assertTrue("Flush should succeed", flushResponse.getFailedShards() == 0);
        assertTrue(
                "Expected latency during flush, got " + duration + "ms",
                duration >= BASE_LATENCY_MS - TIMING_TOLERANCE_MS);
    }

    /** Tests latency injection during merge operations. */
    public void testDiskLatencyDuringMerge() throws Exception {
        assertAcked(
                prepareCreate("disk-merge-test")
                        .setSettings(
                                Settings.builder()
                                        .put("index.number_of_shards", 1)
                                        .put("index.number_of_replicas", 0)
                                        .put("index.store.type", "chaos")));
        ensureGreen();

        Client client = client();

        // Create multiple segments to force merge activity
        for (int i = 0; i < 50; i++) {
            client.prepareIndex("disk-merge-test").setSource("field", "value-" + i).get();
            if (i % 10 == 0) {
                client.admin().indices().prepareFlush("disk-merge-test").get();
            }
        }

        long now = System.currentTimeMillis();
        LatencyInjection experiment = new LatencyInjection(BASE_LATENCY_MS, null, null, null);
        DiskScope diskScope = new DiskScope(List.of("merge"));

        createChaosRule(
                new PutChaosRuleRequest(
                        now,
                        now,
                        now + RULE_DURATION_MS,
                        experiment,
                        List.of(diskScope),
                        InterceptLayer.DISK));

        // Force merge should be affected
        long start = System.currentTimeMillis();
        ForceMergeResponse mergeResponse =
                client.admin().indices().prepareForceMerge("disk-merge-test").setMaxNumSegments(1).get();
        long duration = System.currentTimeMillis() - start;

        assertTrue("Force merge should succeed", mergeResponse.getFailedShards() == 0);
        assertTrue(
                "Expected latency during merge, got " + duration + "ms",
                duration >= BASE_LATENCY_MS - TIMING_TOLERANCE_MS);
    }

    /** Tests error injection during flush (simulates ENOSPC). */
    public void testDiskErrorDuringFlush() throws Exception {
        assertAcked(
                prepareCreate("disk-error-test")
                        .setSettings(
                                Settings.builder()
                                        .put("index.number_of_shards", 1)
                                        .put("index.number_of_replicas", 0)
                                        .put("index.store.type", "chaos")));
        ensureGreen();

        Client client = client();

        // Index data for flush
        for (int i = 0; i < 10; i++) {
            client.prepareIndex("disk-error-test").setSource("field", "value-" + i).get();
        }

        long now = System.currentTimeMillis();
        ErrorInjection experiment = new ErrorInjection(28, "No space left on device (ENOSPC)", 1.0);
        DiskScope diskScope = new DiskScope(List.of("flush"));

        createChaosRule(
                new PutChaosRuleRequest(
                        now,
                        now,
                        now + RULE_DURATION_MS,
                        experiment,
                        List.of(diskScope),
                        InterceptLayer.DISK));

        // Flush should fail due to injected IOException
        FlushResponse flushResponse =
                client.admin().indices().prepareFlush("disk-error-test").get();
        assertTrue(
                "Expected flush failures from error injection",
                flushResponse.getFailedShards() > 0);
    }

    /** Tests that disk chaos only targets specified operations via 'during' scope. */
    public void testDiskScopeSelectivity() throws Exception {
        assertAcked(
                prepareCreate("disk-scope-test")
                        .setSettings(
                                Settings.builder()
                                        .put("index.number_of_shards", 1)
                                        .put("index.number_of_replicas", 0)
                                        .put("index.store.type", "chaos")));
        ensureGreen();

        Client client = client();

        for (int i = 0; i < 10; i++) {
            client.prepareIndex("disk-scope-test").setSource("field", "value-" + i).get();
        }

        long now = System.currentTimeMillis();
        // Only target merge, not flush or read
        LatencyInjection experiment = new LatencyInjection(1000L, null, null, null);
        DiskScope diskScope = new DiskScope(List.of("merge"));

        createChaosRule(
                new PutChaosRuleRequest(
                        now,
                        now,
                        now + RULE_DURATION_MS,
                        experiment,
                        List.of(diskScope),
                        InterceptLayer.DISK));

        // Flush should NOT be affected (only merge is targeted)
        long start = System.currentTimeMillis();
        FlushResponse flushResponse =
                client.admin().indices().prepareFlush("disk-scope-test").get();
        long duration = System.currentTimeMillis() - start;

        assertTrue("Flush should succeed", flushResponse.getFailedShards() == 0);
        assertTrue(
                "Flush should not be delayed when only merge is targeted, got " + duration + "ms",
                duration < TIMING_TOLERANCE_MS);

        // Search (read) should NOT be affected
        start = System.currentTimeMillis();
        client.prepareSearch("disk-scope-test").get();
        duration = System.currentTimeMillis() - start;
        assertTrue(
                "Search should not be delayed when only merge is targeted, got " + duration + "ms",
                duration < TIMING_TOLERANCE_MS);
    }

    /** Tests disk chaos rule expiry. */
    public void testDiskRuleExpiry() throws Exception {
        assertAcked(
                prepareCreate("disk-expiry-test")
                        .setSettings(
                                Settings.builder()
                                        .put("index.number_of_shards", 1)
                                        .put("index.number_of_replicas", 0)
                                        .put("index.store.type", "chaos")));
        ensureGreen();

        Client client = client();

        for (int i = 0; i < 10; i++) {
            client.prepareIndex("disk-expiry-test").setSource("field", "value-" + i).get();
        }

        long now = System.currentTimeMillis();
        long shortDuration = 3000;
        LatencyInjection experiment = new LatencyInjection(BASE_LATENCY_MS, null, null, null);
        DiskScope diskScope = new DiskScope(List.of("flush"));

        createChaosRule(
                new PutChaosRuleRequest(
                        now,
                        now,
                        now + shortDuration,
                        experiment,
                        List.of(diskScope),
                        InterceptLayer.DISK));

        // Flush should be delayed while rule is active
        long start = System.currentTimeMillis();
        client.admin().indices().prepareFlush("disk-expiry-test").get();
        long duration = System.currentTimeMillis() - start;
        assertTrue(
                "Expected latency while rule active, got " + duration + "ms",
                duration >= BASE_LATENCY_MS - TIMING_TOLERANCE_MS);

        // After expiry, flush should be fast
        assertBusy(
                () -> {
                    for (int i = 0; i < 5; i++) {
                        client.prepareIndex("disk-expiry-test")
                                .setSource("field", "fresh-" + i)
                                .get();
                    }
                    long s = System.currentTimeMillis();
                    client.admin().indices().prepareFlush("disk-expiry-test").get();
                    long d = System.currentTimeMillis() - s;
                    assertTrue("Should be fast after expiry, got " + d + "ms", d < TIMING_TOLERANCE_MS);
                },
                shortDuration + TIMING_TOLERANCE_MS,
                TimeUnit.MILLISECONDS);
    }
}
