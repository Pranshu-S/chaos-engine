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
import java.util.concurrent.atomic.AtomicBoolean;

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

public class CPUBurnInjection extends ChaosExperiment {

    private static final Logger log = LogManager.getLogger(CPUBurnInjection.class);
    private double cpuUtilization;
    private int threadCount;
    private long durationMs;

    public CPUBurnInjection(double cpuUtilization, int threadCount, long durationMs) {
        this.cpuUtilization = cpuUtilization;
        this.threadCount = threadCount;
        this.durationMs = durationMs;
    }

    public CPUBurnInjection(StreamInput in) throws IOException {
        this.cpuUtilization = in.readDouble();
        this.threadCount = in.readVInt();
        this.durationMs = in.readVLong();
    }

    public CPUBurnInjection(XContentParser parser) throws IOException {
        while (parser.nextToken() != XContentParser.Token.END_OBJECT) {
            String fieldName = parser.currentName();
            parser.nextToken();
            switch (fieldName) {
                case "cpuUtilization":
                    this.cpuUtilization = parser.doubleValue();
                    break;
                case "threadCount":
                    this.threadCount = parser.intValue();
                    break;
                case "durationMs":
                    this.durationMs = parser.longValue();
                    break;
                default:
                    parser.skipChildren();
            }
        }
    }

    @Override
    protected void writeInner(StreamOutput out) throws IOException {
        out.writeDouble(cpuUtilization);
        out.writeVInt(threadCount);
        out.writeVLong(durationMs);
    }

    @Override
    protected ExperimentType getExperimentType() {
        return ExperimentType.CPU_BURN;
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

        log.info(
                "Starting CPU burn: {}% utilization, {} threads, {}ms duration",
                cpuUtilization * 100, threadCount, durationMs);

        return () -> {
            AtomicBoolean stopBurn = new AtomicBoolean(false);

            for (int i = 0; i < threadCount; i++) {
                threadPool
                        .executor(ThreadPool.Names.GENERIC)
                        .execute(
                                () -> {
                                    long workTime = (long) (100 * cpuUtilization);
                                    long sleepTime = 100 - workTime;

                                    while (!stopBurn.get()) {
                                        long start = System.currentTimeMillis();
                                        while (System.currentTimeMillis() - start < workTime) {
                                            // Busy wait to consume CPU
                                        }
                                        if (sleepTime > 0) {
                                            try {
                                                Thread.sleep(sleepTime);
                                            } catch (InterruptedException e) {
                                                Thread.currentThread().interrupt();
                                                break;
                                            }
                                        }
                                    }
                                });
            }

            threadPool.schedule(
                    () -> {
                        stopBurn.set(true);
                        log.debug("Stopped CPU burn");
                    },
                    timeValueMillis(durationMs),
                    ThreadPool.Names.GENERIC);

            proceed.run();
        };
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder builder, Params params) throws IOException {
        builder.field("type", "cpu_burn");
        builder.field("cpu_utilization", cpuUtilization);
        builder.field("thread_count", threadCount);
        builder.field("duration_ms", durationMs);
        return builder;
    }

    /**
     * Burns CPU cycles for the configured duration during a blob store operation. Uses the managed
     * {@link ThreadPool} to schedule worker threads and a {@link CountDownLatch} to ensure all
     * workers have stopped before returning.
     *
     * @param blobName the name of the blob being operated on.
     * @param threadPool the OpenSearch thread pool used to schedule CPU burn workers.
     * @throws InterruptedException if the calling thread is interrupted during the burn.
     */
    @Override
    public void applyToBlob(String blobName, ThreadPool threadPool) throws Exception {
        log.info(
                "Starting CPU burn: {}% utilization, {} threads, {}ms duration on blob: {}",
                cpuUtilization * 100, threadCount, durationMs, blobName);

        AtomicBoolean stopBurn = new AtomicBoolean(false);
        CountDownLatch latch = new CountDownLatch(threadCount);

        for (int i = 0; i < threadCount; i++) {
            threadPool
                    .executor(ThreadPool.Names.GENERIC)
                    .execute(
                            () -> {
                                try {
                                    long workTime = (long) (100 * cpuUtilization);
                                    long sleepTime = 100 - workTime;

                                    while (!stopBurn.get()) {
                                        long start = System.currentTimeMillis();
                                        while (System.currentTimeMillis() - start < workTime) {
                                            // Busy wait to consume CPU
                                        }
                                        if (sleepTime > 0) {
                                            try {
                                                Thread.sleep(sleepTime);
                                            } catch (InterruptedException e) {
                                                Thread.currentThread().interrupt();
                                                break;
                                            }
                                        }
                                    }
                                } finally {
                                    latch.countDown();
                                }
                            });
        }

        try {
            Thread.sleep(durationMs);
        } finally {
            stopBurn.set(true);
            latch.await(5, java.util.concurrent.TimeUnit.SECONDS);
        }
        log.info("Completed CPU burn on blob: {}", blobName);
    }
}
