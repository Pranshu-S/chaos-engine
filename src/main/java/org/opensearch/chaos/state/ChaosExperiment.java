/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.state;

import java.io.IOException;

import org.opensearch.chaos.experiments.CPUBurnInjection;
import org.opensearch.chaos.experiments.ErrorInjection;
import org.opensearch.chaos.experiments.LatencyInjection;
import org.opensearch.chaos.experiments.MemoryPressureInjection;
import org.opensearch.chaos.experiments.PacketDropInjection;
import org.opensearch.chaos.experiments.ThrottleInjection;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.common.io.stream.Writeable;
import org.opensearch.core.xcontent.ToXContentFragment;
import org.opensearch.core.xcontent.XContentParser;
import org.opensearch.core.xcontent.XContentParserUtils;
import org.opensearch.threadpool.ThreadPool;
import org.opensearch.transport.Transport;
import org.opensearch.transport.TransportRequest;
import org.opensearch.transport.TransportRequestOptions;
import org.opensearch.transport.TransportResponseHandler;

/**
 * {@code ChaosExperiment} represents a high-level chaos test definition that can be persisted in
 * cluster state and exposed via REST APIs.
 *
 * <p>Each experiment describes a category of failure to be injected into the system, such as
 * artificial latency, network partitions, or request drops. At present, only {@link
 * ExperimentType#LATENCY} is implemented, but the model is extensible for additional experiment
 * types.
 *
 * <p>This class serves as the foundation for chaos experiments at the experiment level,
 * complementing lower-level rule definitions such as {@code ChaosRule} for fine-grained targeting.
 */
public abstract class ChaosExperiment implements Writeable, ToXContentFragment {

    public enum ExperimentType {
        LATENCY,
        ERROR,
        PACKET_DROP,
        MEMORY_PRESSURE,
        CPU_BURN,
        RESPONSE_CORRUPTION,
        THROTTLE
    }

    protected abstract void writeInner(StreamOutput out) throws IOException;

    protected abstract ExperimentType getExperimentType();

    @Override
    public void writeTo(StreamOutput out) throws IOException {
        out.writeString(getExperimentType().name());
        writeInner(out);
    }

    public static ChaosExperiment readFrom(StreamInput in) throws IOException {
        ExperimentType type = ExperimentType.valueOf(in.readString());
        switch (type) {
            case LATENCY:
                return new LatencyInjection(in);
            case ERROR:
                return new ErrorInjection(in);
            case PACKET_DROP:
                return new PacketDropInjection(in);
            case MEMORY_PRESSURE:
                return new MemoryPressureInjection(in);
            case CPU_BURN:
                return new CPUBurnInjection(in);
            case THROTTLE:
                return new ThrottleInjection(in);
            default:
                throw new IllegalArgumentException("Unknown experiment type: " + type);
        }
    }

    public static ChaosExperiment parse(XContentParser parser) throws IOException {
        XContentParserUtils.ensureExpectedToken(
                XContentParser.Token.START_OBJECT, parser.currentToken(), parser);

        String typeName = null;
        while (parser.nextToken() != XContentParser.Token.END_OBJECT) {
            String field = parser.currentName();
            parser.nextToken();
            if ("type".equals(field)) {
                typeName = parser.text();
                break;
            } else {
                parser.skipChildren();
            }
        }

        if (typeName == null) throw new IllegalArgumentException("[experiment.type] is required");

        ExperimentType experimentType =
                ExperimentType.valueOf(typeName.toUpperCase(java.util.Locale.ROOT));
        switch (experimentType) {
            case LATENCY:
                return new LatencyInjection(parser);
            case ERROR:
                return new ErrorInjection(parser);
            case PACKET_DROP:
                return new PacketDropInjection(parser);
            case MEMORY_PRESSURE:
                return new MemoryPressureInjection(parser);
            case CPU_BURN:
                return new CPUBurnInjection(parser);
            case THROTTLE:
                return new ThrottleInjection(parser);
            default:
                throw new IllegalArgumentException("Unknown experiment type: " + experimentType);
        }
    }

    public abstract Runnable apply(
            Runnable proceed,
            String action,
            Transport.Connection connection,
            TransportRequest request,
            TransportRequestOptions options,
            TransportResponseHandler<?> handler,
            ThreadPool threadPool)
            throws Exception;

    /**
     * Applies this chaos experiment to a blob store operation.
     *
     * <p>Subclasses override this method to inject faults (latency, errors, resource pressure,
     * etc.) into blob read, write, or delete paths. The default implementation throws {@link
     * UnsupportedOperationException} for experiment types that do not support blob targeting.
     *
     * @param blobName the name of the blob being operated on.
     * @param threadPool the OpenSearch thread pool for scheduling asynchronous work.
     * @throws Exception if the experiment injects a failure or an unexpected error occurs.
     */
    public void applyToBlob(String blobName, ThreadPool threadPool) throws Exception {
        throw new UnsupportedOperationException("Not targeted to BLOB: " + getExperimentType());
    }

    /**
     * Applies this chaos experiment to a disk/IO operation.
     *
     * <p>Subclasses override this method to inject faults (latency, errors, etc.) into disk
     * operations such as merge, flush, fsync, or read. The default implementation throws {@link
     * UnsupportedOperationException} for experiment types that do not support disk targeting.
     *
     * @param fileName the name of the file being operated on.
     * @param operation the disk operation type (e.g., "merge", "flush", "fsync", "read").
     * @param threadPool the OpenSearch thread pool for scheduling asynchronous work.
     * @throws Exception if the experiment injects a failure or an unexpected error occurs.
     */
    public void applyToDisk(String fileName, String operation, ThreadPool threadPool)
            throws Exception {
        throw new UnsupportedOperationException("Not targeted to DISK: " + getExperimentType());
    }
}
