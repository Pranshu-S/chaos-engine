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
import java.util.ArrayList;
import java.util.List;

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

public class MemoryPressureInjection extends ChaosExperiment {

    private static final Logger log = LogManager.getLogger(MemoryPressureInjection.class);
    private long memoryToConsumeMB;
    private long holdDurationMs;
    private static final List<byte[]> memoryHolders = new ArrayList<>();

    public MemoryPressureInjection(long memoryToConsumeMB, long holdDurationMs) {
        this.memoryToConsumeMB = memoryToConsumeMB;
        this.holdDurationMs = holdDurationMs;
    }

    public MemoryPressureInjection(StreamInput in) throws IOException {
        this.memoryToConsumeMB = in.readVLong();
        this.holdDurationMs = in.readVLong();
    }

    public MemoryPressureInjection(XContentParser parser) throws IOException {
        while (parser.nextToken() != XContentParser.Token.END_OBJECT) {
            String fieldName = parser.currentName();
            parser.nextToken();
            switch (fieldName) {
                case "memoryToConsumeMB":
                    this.memoryToConsumeMB = parser.longValue();
                    break;
                case "holdDurationMs":
                    this.holdDurationMs = parser.longValue();
                    break;
                default:
                    parser.skipChildren();
            }
        }
    }

    @Override
    protected void writeInner(StreamOutput out) throws IOException {
        out.writeVLong(memoryToConsumeMB);
        out.writeVLong(holdDurationMs);
    }

    @Override
    protected ExperimentType getExperimentType() {
        return ExperimentType.MEMORY_PRESSURE;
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

        log.info("Consuming {}MB memory for {}ms", memoryToConsumeMB, holdDurationMs);

        return () -> {
            byte[] memory = new byte[(int) (memoryToConsumeMB * 1024 * 1024)];
            synchronized (memoryHolders) {
                memoryHolders.add(memory);
            }

            threadPool.schedule(
                    () -> {
                        synchronized (memoryHolders) {
                            memoryHolders.remove(memory);
                        }
                        log.debug("Released {}MB memory", memoryToConsumeMB);
                    },
                    timeValueMillis(holdDurationMs),
                    ThreadPool.Names.GENERIC);

            proceed.run();
        };
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder builder, Params params) throws IOException {
        builder.field("type", "memory_pressure");
        builder.field("memory_to_consume_mb", memoryToConsumeMB);
        builder.field("hold_duration_ms", holdDurationMs);
        return builder;
    }

    /**
     * Consumes heap memory for the configured duration to simulate GC pressure during a blob store
     * operation. Memory is guaranteed to be released via a {@code finally} block even if the
     * holding thread is interrupted.
     *
     * @param blobName the name of the blob being operated on.
     * @param threadPool the OpenSearch thread pool (unused; memory hold requires blocking).
     * @throws IllegalArgumentException if {@code memoryToConsumeMB} exceeds 2047.
     * @throws InterruptedException if the holding thread is interrupted.
     */
    @Override
    public void applyToBlob(String blobName, ThreadPool threadPool) throws Exception {
        log.info("Consuming {}MB memory for {}ms", memoryToConsumeMB, holdDurationMs);
        if (memoryToConsumeMB > 2047) {
            throw new IllegalArgumentException(
                    "memoryToConsumeMB must be <= 2047 (requested: " + memoryToConsumeMB + ")");
        }
        byte[] memory = new byte[(int) (memoryToConsumeMB * 1024 * 1024)];
        synchronized (memoryHolders) {
            memoryHolders.add(memory);
        }
        try {
            Thread.sleep(holdDurationMs);
        } finally {
            synchronized (memoryHolders) {
                memoryHolders.remove(memory);
            }
        }
        log.info("Released {}MB memory for blob: {}", memoryToConsumeMB, blobName);
    }
}
