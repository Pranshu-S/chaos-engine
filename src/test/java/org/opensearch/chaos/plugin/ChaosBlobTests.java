package org.opensearch.chaos.plugin;

import org.opensearch.chaos.experiments.LatencyInjection;
import static org.junit.Assert.*;
import org.junit.Test;

public class ChaosBlobTests {

    @Test
    public void testLatencyApplyToBlob() throws Exception {
        LatencyInjection latency = new LatencyInjection(500L, null, null, null);
        long start = System.currentTimeMillis();
        latency.applyToBlob("test-blob");
        long elapsed = System.currentTimeMillis() - start;
        assertTrue("Should have delayed at least 400ms, was: " + elapsed + "ms",
                elapsed >= 400);
    }

    @Test
    public void testLatencyApplyToBlobSkippedBySampling() throws Exception {
        LatencyInjection latency = new LatencyInjection(2000L, null, 0.0, null);
        long start = System.currentTimeMillis();
        latency.applyToBlob("test-blob");
        long elapsed = System.currentTimeMillis() - start;
        assertTrue("Should have skipped injection, was: " + elapsed + "ms",
                elapsed < 500);
    }
}