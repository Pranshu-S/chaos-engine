/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.experiments;

import java.io.IOException;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.opensearch.chaos.state.ChaosExperiment;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.core.xcontent.XContentParser;
import org.opensearch.threadpool.ThreadPool;
import org.opensearch.transport.Transport.Connection;
import org.opensearch.transport.TransportException;
import org.opensearch.transport.TransportRequest;
import org.opensearch.transport.TransportRequestOptions;
import org.opensearch.transport.TransportResponseHandler;

public class ErrorInjection extends ChaosExperiment {

    private static final Logger log = LogManager.getLogger(ErrorInjection.class);
    private int errorCode;
    private String errorMessage;
    private Double errorRate;

    public ErrorInjection(int errorCode, String errorMessage, Double errorRate) {
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.errorRate = errorRate;
    }

    public ErrorInjection(StreamInput in) throws IOException {
        this.errorCode = in.readVInt();
        this.errorMessage = in.readOptionalString();
        this.errorRate = in.readBoolean() ? in.readDouble() : null;
    }

    public ErrorInjection(XContentParser parser) throws IOException {
        while (parser.nextToken() != XContentParser.Token.END_OBJECT) {
            String fieldName = parser.currentName();
            parser.nextToken();
            switch (fieldName) {
                case "errorCode":
                    this.errorCode = parser.intValue();
                    break;
                case "errorMessage":
                    this.errorMessage = parser.text();
                    break;
                case "errorRate":
                    this.errorRate = parser.doubleValue();
                    break;
                default:
                    parser.skipChildren();
            }
        }
    }

    @Override
    protected void writeInner(StreamOutput out) throws IOException {
        out.writeVInt(errorCode);
        out.writeOptionalString(errorMessage);
        out.writeOptionalDouble(errorRate);
    }

    @Override
    protected ExperimentType getExperimentType() {
        return ExperimentType.ERROR;
    }

    @Override
    public Runnable apply(
            Runnable proceed,
            String action,
            Connection connection,
            TransportRequest request,
            TransportRequestOptions options,
            TransportResponseHandler<?> handler,
            ThreadPool threadPool) {
        if (errorRate != null && Math.random() > errorRate) {
            return proceed;
        }

        log.info("Injecting error {} with message: {}", errorCode, errorMessage);
        return () -> {
            handler.handleException(
                    new TransportException("Chaos Error " + errorCode + ": " + errorMessage));
        };
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder builder, Params params) throws IOException {
        builder.field("type", "error");
        builder.field("error_code", errorCode);
        if (errorMessage != null) builder.field("error_message", errorMessage);
        if (errorRate != null) builder.field("error_rate", errorRate);
        return builder;
    }

    /**
     * Injects an error into a blob store operation by throwing an {@link IOException}. Respects the
     * configured error rate — if the random sample exceeds the rate, the operation proceeds
     * normally.
     *
     * @param blobName the name of the blob being operated on.
     * @param threadPool the OpenSearch thread pool (unused for error injection).
     * @throws IOException always when the error rate check passes.
     */
    @Override
    public void applyToBlob(String blobName, ThreadPool threadPool) throws Exception {
        if (errorRate != null && Math.random() > errorRate) {
            return;
        }
        log.info("Applying error injection to blob: {}", blobName);
        throw new IOException("Chaos Error " + errorCode + ": " + errorMessage);
    }

    /**
     * Injects an error into a disk operation by throwing an {@link IOException}. Respects the
     * configured error rate.
     *
     * @param fileName the name of the file being operated on.
     * @param operation the disk operation type (e.g., "merge", "flush", "fsync", "read").
     * @param threadPool the OpenSearch thread pool (unused for error injection).
     * @throws IOException when the error rate check passes.
     */
    @Override
    public void applyToDisk(String fileName, String operation, ThreadPool threadPool)
            throws Exception {
        if (errorRate != null && Math.random() > errorRate) {
            return;
        }
        log.info("Applying error injection to disk op [{}] file [{}]", operation, fileName);
        throw new IOException("Chaos Error " + errorCode + ": " + errorMessage);
    }
}
