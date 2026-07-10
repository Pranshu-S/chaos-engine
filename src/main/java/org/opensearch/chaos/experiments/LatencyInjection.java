/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.experiments;

import static org.opensearch.common.unit.TimeValue.timeValueMillis;

import java.io.IOException;
import java.util.concurrent.CountDownLatch;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.opensearch.chaos.state.ChaosExperiment;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.core.xcontent.XContentParser;
import org.opensearch.threadpool.ThreadPool;
import org.opensearch.transport.Transport;
import org.opensearch.transport.TransportRequest;
import org.opensearch.transport.TransportRequestOptions;
import org.opensearch.transport.TransportResponseHandler;

/**
 * {@code LatencyInjection} represents a concrete chaos experiment that introduces artificial
 * latency into the system.
 *
 * <p>This class extends {@link ChaosExperiment} and adds parameters specific to latency injection,
 * such as a fixed delay, optional jitter, a sampling rate, and the target thread pool where the
 * delay should be applied.
 *
 * <h2>Example JSON Output</h2>
 *
 * <pre>
 * {
 *   "type": "latency",
 *   "delay_ms": 500,
 *   "jitter_ms": 100,
 *   "sample": 0.5,
 *   "thread_pool": "generic"
 * }
 * </pre>
 */
public class LatencyInjection extends ChaosExperiment {

    private static final Logger log = LogManager.getLogger(LatencyInjection.class);
    private long delayMs;
    private Long jitterMs;
    private Double sample;
    private String threadPoolName;

    public LatencyInjection(long delayMs, Long jitterMs, Double sample, String threadPoolName) {
        this.delayMs = delayMs;
        this.jitterMs = jitterMs;
        this.sample = sample;
        this.threadPoolName = threadPoolName;
    }

    public LatencyInjection(StreamInput in) throws IOException {
        this.delayMs = in.readVLong();
        this.jitterMs = in.readBoolean() ? in.readVLong() : null;
        this.sample = in.readBoolean() ? in.readDouble() : null;
        this.threadPoolName = in.readOptionalString();
    }

    public LatencyInjection(XContentParser parser) throws IOException {
        while (parser.nextToken() != XContentParser.Token.END_OBJECT) {
            String fieldName = parser.currentName();
            parser.nextToken();
            switch (fieldName) {
                case "delayMs":
                    this.delayMs = parser.longValue();
                    break;
                case "jitterMs":
                    this.jitterMs = parser.longValue();
                    break;
                case "sample":
                    this.sample = parser.doubleValue();
                    break;
                case "threadPoolName":
                    this.threadPoolName = parser.text();
                    break;
                default:
                    parser.skipChildren();
            }
        }
    }

    @Override
    protected void writeInner(StreamOutput out) throws IOException {
        out.writeVLong(delayMs);
        out.writeOptionalVLong(jitterMs);
        out.writeOptionalDouble(sample);
        out.writeOptionalString(threadPoolName);
    }

    @Override
    protected ExperimentType getExperimentType() {
        return ExperimentType.LATENCY;
    }

    @Override
    public Runnable apply(
            Runnable proceed,
            String action,
            Transport.Connection connection,
            TransportRequest request,
            TransportRequestOptions options,
            TransportResponseHandler<?> handler,
            ThreadPool threadPool) {
        double randomSample = Math.random();
        if (sample != null && randomSample > sample) {
            log.debug(
                    "Skipping latency injection - sample {} > threshold {}", randomSample, sample);
            return proceed;
        }

        String pool = (threadPoolName != null) ? threadPoolName : ThreadPool.Names.GENERIC;
        long jitter = (jitterMs != null && jitterMs > 0) ? (long) (Math.random() * jitterMs) : 0;
        final long finalDelay = delayMs + jitter;

        log.info(
                "Applying latency injection: base={}ms, jitter={}ms, total={}ms, pool={},"
                        + " action={}",
                delayMs,
                jitter,
                finalDelay,
                pool,
                action);
        return () -> {
            log.debug("Scheduling delayed execution for {}ms", finalDelay);
            threadPool.schedule(proceed, timeValueMillis(finalDelay), pool);
        };
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder builder, Params params) throws IOException {
        builder.field("type", ExperimentType.LATENCY.toString().toLowerCase(java.util.Locale.ROOT));
        builder.field("delay_ms", delayMs);
        if (jitterMs != null) builder.field("jitter_ms", jitterMs);
        if (sample != null) builder.field("sample", sample);
        if (threadPoolName != null) builder.field("thread_pool", threadPoolName);
        return builder;
    }

    /**
     * Injects artificial latency into a blob store operation by scheduling a delayed countdown on
     * the managed thread pool and awaiting its completion via a {@link CountDownLatch}. Respects
     * the configured sample rate and applies jitter if configured.
     *
     * @param blobName the name of the blob being operated on.
     * @param threadPool the OpenSearch thread pool used to schedule the delay.
     * @throws InterruptedException if the waiting thread is interrupted.
     */
    @Override
    public void applyToBlob(String blobName, ThreadPool threadPool) throws Exception {
        double randomSample = Math.random();
        if (sample != null && randomSample > sample) {
            log.debug(
                    "Skipping latency injection - sample {} > threshold {}", randomSample, sample);
            return;
        }
        long jitter = (jitterMs != null && jitterMs > 0) ? (long) (Math.random() * jitterMs) : 0;
        long totalDelay = delayMs + jitter;
        log.info("Applying latency injection to blob: {} with delay {}ms", blobName, totalDelay);

        CountDownLatch latch = new CountDownLatch(1);
        threadPool.schedule(
                latch::countDown,
                timeValueMillis(totalDelay),
                threadPoolName != null ? threadPoolName : ThreadPool.Names.GENERIC);
        latch.await();

        log.info("Completed latency injection to blob: {}", blobName);
    }

    /**
     * Injects artificial latency into a disk operation by scheduling a delayed countdown on the
     * managed thread pool and awaiting its completion via a {@link CountDownLatch}. Respects the
     * configured sample rate and applies jitter if configured.
     *
     * @param fileName the name of the file being operated on.
     * @param operation the disk operation type (e.g., "merge", "flush", "fsync", "read").
     * @param threadPool the OpenSearch thread pool used to schedule the delay.
     * @throws InterruptedException if the waiting thread is interrupted.
     */
    @Override
    public void applyToDisk(String fileName, String operation, ThreadPool threadPool)
            throws Exception {
        double randomSample = Math.random();
        if (sample != null && randomSample > sample) {
            log.debug(
                    "Skipping latency injection - sample {} > threshold {}", randomSample, sample);
            return;
        }
        long jitter = (jitterMs != null && jitterMs > 0) ? (long) (Math.random() * jitterMs) : 0;
        long totalDelay = delayMs + jitter;
        log.info(
                "Applying latency injection to disk op [{}] file [{}] with delay {}ms",
                operation,
                fileName,
                totalDelay);

        CountDownLatch latch = new CountDownLatch(1);
        threadPool.schedule(
                latch::countDown,
                timeValueMillis(totalDelay),
                threadPoolName != null ? threadPoolName : ThreadPool.Names.GENERIC);
        latch.await();
    }
}
