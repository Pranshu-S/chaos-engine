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
import java.util.concurrent.atomic.AtomicLong;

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

public class ThrottleInjection extends ChaosExperiment {

    private static final Logger log = LogManager.getLogger(ThrottleInjection.class);

    private int maxRequests;
    private long windowMs;
    private long delayMs;
    private double errorRate;
    private String errorMessage;

    private final AtomicLong requestCount = new AtomicLong(0);
    private volatile long windowStart = System.currentTimeMillis();

    public ThrottleInjection(
            int maxRequests, long windowMs, long delayMs, double errorRate, String errorMessage) {
        this.maxRequests = maxRequests;
        this.windowMs = windowMs;
        this.delayMs = delayMs;
        this.errorRate = errorRate;
        this.errorMessage = errorMessage != null ? errorMessage : "Throttle limit exceeded";
    }

    public ThrottleInjection(StreamInput in) throws IOException {
        this.maxRequests = in.readVInt();
        this.windowMs = in.readVLong();
        this.delayMs = in.readVLong();
        this.errorRate = in.readDouble();
        this.errorMessage = in.readOptionalString();
    }

    public ThrottleInjection(XContentParser parser) throws IOException {
        while (parser.nextToken() != XContentParser.Token.END_OBJECT) {
            String fieldName = parser.currentName();
            parser.nextToken();
            switch (fieldName) {
                case "maxRequests":
                    maxRequests = parser.intValue();
                    break;
                case "windowMs":
                    windowMs = parser.longValue();
                    break;
                case "delayMs":
                    delayMs = parser.longValue();
                    break;
                case "errorRate":
                    errorRate = parser.doubleValue();
                    break;
                case "errorMessage":
                    errorMessage = parser.text();
                    break;
                default:
                    parser.skipChildren();
            }
        }
        this.errorMessage = errorMessage != null ? errorMessage : "Throttle limit exceeded";
    }

    @Override
    protected void writeInner(StreamOutput out) throws IOException {
        out.writeVInt(maxRequests);
        out.writeVLong(windowMs);
        out.writeVLong(delayMs);
        out.writeDouble(errorRate);
        out.writeOptionalString(errorMessage);
    }

    @Override
    protected ExperimentType getExperimentType() {
        return ExperimentType.THROTTLE;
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
        return proceed;
    }

    @Override
    public void applyToBlob(String blobName, ThreadPool threadPool) throws Exception {
        long count;
        synchronized (this) {
            long now = System.currentTimeMillis();
            if (now - windowStart > windowMs) {
                requestCount.set(0);
                windowStart = now;
            }
            count = requestCount.incrementAndGet();
        }

        if (count <= maxRequests) {
            log.debug(
                    "Throttle pass-through for blob [{}], request [{}/{}]",
                    blobName,
                    count,
                    maxRequests);
            return;
        }

        log.info(
                "Throttling blob [{}], request [{}/{}] — injecting {}ms delay",
                blobName,
                count,
                maxRequests,
                delayMs);

        CountDownLatch latch = new CountDownLatch(1);
        threadPool.schedule(latch::countDown, timeValueMillis(delayMs), ThreadPool.Names.GENERIC);
        latch.await();

        if (Math.random() < errorRate) {
            log.info("Throttle error injection for blob [{}]: {}", blobName, errorMessage);
            throw new IOException(errorMessage);
        }
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder builder, Params params) throws IOException {
        builder.field("type", "throttle");
        builder.field("max_requests", maxRequests);
        builder.field("window_ms", windowMs);
        builder.field("delay_ms", delayMs);
        builder.field("error_rate", errorRate);
        if (errorMessage != null) builder.field("error_message", errorMessage);
        return builder;
    }
}
