/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.state;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.opensearch.Version;
import org.opensearch.cluster.ClusterState;
import org.opensearch.cluster.Diff;
import org.opensearch.cluster.NamedDiff;
import org.opensearch.cluster.metadata.Metadata;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.xcontent.ToXContentFragment;
import org.opensearch.core.xcontent.XContentBuilder;

public class TraceMetadata implements Metadata.Custom, ToXContentFragment {

    public static final String NAME = "trace_requests";
    private final List<TraceRequest> traceRequests;

    public TraceMetadata(List<TraceRequest> traceRequests) {
        this.traceRequests = traceRequests;
    }

    public TraceMetadata(StreamInput in) throws IOException {
        int n = in.readVInt();
        this.traceRequests = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            this.traceRequests.add(new TraceRequest(in));
        }
    }

    @Override
    public void writeTo(StreamOutput out) throws IOException {
        out.writeVInt(traceRequests.size());
        for (TraceRequest r : traceRequests) r.writeTo(out);
    }

    @Override
    public String getWriteableName() {
        return NAME;
    }

    @Override
    public EnumSet<Metadata.XContentContext> context() {
        return EnumSet.of(Metadata.XContentContext.API, Metadata.XContentContext.GATEWAY);
    }

    @Override
    public Version getMinimalSupportedVersion() {
        return Version.V_2_0_0;
    }

    @Override
    // todo: Modify this to read diff instead
    public Diff<Metadata.Custom> diff(Metadata.Custom previousState) {
        final TraceMetadata self = this;
        return new NamedDiff<>() {
            @Override
            public String getWriteableName() {
                return NAME;
            }

            @Override
            public void writeTo(StreamOutput out) throws IOException {
                self.writeTo(out);
            }

            @Override
            public Metadata.Custom apply(Metadata.Custom part) {
                return self;
            }
        };
    }

    // todo: Modify this to read diff instead
    public static NamedDiff<Metadata.Custom> readDiffFrom(StreamInput in) throws IOException {
        final TraceMetadata m = new TraceMetadata(in);
        return new NamedDiff<>() {
            @Override
            public String getWriteableName() {
                return NAME;
            }

            @Override
            public void writeTo(StreamOutput out) throws IOException {
                m.writeTo(out);
            }

            @Override
            public Metadata.Custom apply(Metadata.Custom part) {
                return m;
            }
        };
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder b, Params params) throws IOException {
        b.field("trace_requests");
        b.startArray();
        for (var r : traceRequests) {
            r.toXContent(b, params);
        }
        b.endArray();
        return b;
    }

    public List<TraceRequest> getTraceRequests() {
        return traceRequests;
    }

    public List<TraceRequest> getActiveRequests() {
        return traceRequests.stream().filter(TraceRequest::isActive).toList();
    }

    public static TraceMetadata get(ClusterState state) {
        if (state == null || state.metadata() == null) return null;
        return state.metadata().custom(NAME);
    }
}
