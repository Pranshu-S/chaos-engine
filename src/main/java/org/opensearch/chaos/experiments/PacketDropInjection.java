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
import org.opensearch.transport.Transport;
import org.opensearch.transport.TransportRequest;
import org.opensearch.transport.TransportRequestOptions;
import org.opensearch.transport.TransportResponseHandler;

public class PacketDropInjection extends ChaosExperiment {

    private static final Logger log = LogManager.getLogger(PacketDropInjection.class);
    private double dropRate;
    private boolean dropRequests;
    private boolean dropResponses;

    public PacketDropInjection(double dropRate, boolean dropRequests, boolean dropResponses) {
        this.dropRate = dropRate;
        this.dropRequests = dropRequests;
        this.dropResponses = dropResponses;
    }

    public PacketDropInjection(StreamInput in) throws IOException {
        this.dropRate = in.readDouble();
        this.dropRequests = in.readBoolean();
        this.dropResponses = in.readBoolean();
    }

    public PacketDropInjection(XContentParser parser) throws IOException {
        while (parser.nextToken() != XContentParser.Token.END_OBJECT) {
            String fieldName = parser.currentName();
            parser.nextToken();
            switch (fieldName) {
                case "dropRate":
                    this.dropRate = parser.doubleValue();
                    break;
                case "dropRequests":
                    this.dropRequests = parser.booleanValue();
                    break;
                case "dropResponses":
                    this.dropResponses = parser.booleanValue();
                    break;
                default:
                    parser.skipChildren();
            }
        }
    }

    @Override
    protected void writeInner(StreamOutput out) throws IOException {
        out.writeDouble(dropRate);
        out.writeBoolean(dropRequests);
        out.writeBoolean(dropResponses);
    }

    @Override
    protected ExperimentType getExperimentType() {
        return ExperimentType.PACKET_DROP;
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
        if (Math.random() > dropRate) {
            return proceed;
        }

        log.info("Dropping packet for action: {}", action);
        return () -> {
            // Simply don't execute - simulates packet drop
        };
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder builder, Params params) throws IOException {
        builder.field("type", "packet_drop");
        builder.field("drop_rate", dropRate);
        builder.field("drop_requests", dropRequests);
        builder.field("drop_responses", dropResponses);
        return builder;
    }

    /**
     * Simulates a packet drop for a blob store operation. When the drop rate check passes, throws
     * an {@link IOException} to simulate an I/O failure — the blob-layer equivalent of a dropped
     * packet at the transport layer.
     *
     * @param blobName the name of the blob being operated on.
     * @param threadPool the OpenSearch thread pool (unused for packet drop).
     * @throws IOException when the drop rate check triggers, simulating a network failure.
     */
    @Override
    public void applyToBlob(String blobName, ThreadPool threadPool) throws Exception {
        if (Math.random() > dropRate) {
            return;
        }
        log.info("Dropping packet for blob: {}", blobName);
        throw new IOException("Chaos packet drop for blob: " + blobName);
    }
}
