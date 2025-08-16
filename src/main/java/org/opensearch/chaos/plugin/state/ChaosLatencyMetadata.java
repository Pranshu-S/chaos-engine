package org.opensearch.chaos.plugin.state;

import org.opensearch.Version;
import org.opensearch.cluster.Diff;
import org.opensearch.cluster.NamedDiff;
import org.opensearch.cluster.metadata.Metadata;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.xcontent.ToXContentFragment;
import org.opensearch.core.xcontent.XContentBuilder;

import java.io.IOException;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

public class ChaosLatencyMetadata implements Metadata.Custom, ToXContentFragment {
    public static final String NAME = "chaos_latency";

    private final long delayMs;
    private final long expiresAt;
    private final Selector selector; // may be null

    public ChaosLatencyMetadata(long delayMs, long expiresAt, Selector selector) {
        this.delayMs = delayMs;
        this.expiresAt = expiresAt;
        this.selector = selector;
    }

    public ChaosLatencyMetadata(StreamInput in) throws IOException {
        this.delayMs = in.readVLong();
        this.expiresAt = in.readZLong();
        if (in.readBoolean()) {
            this.selector = new Selector(in);
        } else {
            this.selector = null;
        }
    }

    public long delayMs()   { return delayMs; }
    public long expiresAt() { return expiresAt; }
    public Selector selector() { return selector; }

    @Override public String getWriteableName() { return NAME; }

    @Override
    public void writeTo(StreamOutput out) throws IOException {
        out.writeVLong(delayMs);
        out.writeZLong(expiresAt);
        out.writeBoolean(selector != null);
        if (selector != null) selector.writeTo(out);
    }

    @Override
    public Diff<Metadata.Custom> diff(Metadata.Custom previousState) {
        final ChaosLatencyMetadata self = this;
        return new NamedDiff<>() {
            @Override public String getWriteableName() { return NAME; }
            @Override public void writeTo(StreamOutput out) throws IOException { self.writeTo(out); }
            @Override public Metadata.Custom apply(Metadata.Custom part) { return self; }
        };
    }

    // For cluster-state JSON (fields-only)
    @Override
    public XContentBuilder toXContent(XContentBuilder b, Params params) throws IOException {
        b.field("delay_ms", delayMs);
        b.field("expires_at", expiresAt);
        if (selector != null) {
            b.startObject("selector");
            if (selector.direction != null) b.field("direction", selector.direction);
            if (selector.nodes != null) {
                b.startObject("nodes");
                if (selector.nodes.ids != null) b.field("ids", selector.nodes.ids);
                if (selector.nodes.names != null) b.field("names", selector.nodes.names);
                if (selector.nodes.roles != null) b.field("roles", selector.nodes.roles);
                if (selector.nodes.attributes != null) b.field("attributes", selector.nodes.attributes);
                b.endObject();
            }
            if (selector.actions != null && selector.actions.allowGlobs != null) {
                b.startObject("actions");
                b.field("allow_globs", selector.actions.allowGlobs);
                b.endObject();
            }
            b.endObject();
        }
        return b;
    }

    @Override public EnumSet<Metadata.XContentContext> context() {
        return EnumSet.of(Metadata.XContentContext.API, Metadata.XContentContext.GATEWAY);
    }

    @Override public Version getMinimalSupportedVersion() {
        return Version.V_2_0_0; // or Version.CURRENT.minimumCompatibilityVersion()
    }

    public static ChaosLatencyMetadata get(org.opensearch.cluster.ClusterState state) {
        if (state == null || state.metadata() == null) return null;
        return state.metadata().custom(NAME);
    }

    public static org.opensearch.cluster.NamedDiff<org.opensearch.cluster.metadata.Metadata.Custom>
    readDiffFrom(org.opensearch.core.common.io.stream.StreamInput in) throws java.io.IOException {
        final ChaosLatencyMetadata meta = new ChaosLatencyMetadata(in);
        return new org.opensearch.cluster.NamedDiff<>() {
            @Override public String getWriteableName() { return NAME; }
            @Override public void writeTo(org.opensearch.core.common.io.stream.StreamOutput out) throws java.io.IOException {
                meta.writeTo(out);
            }
            @Override public org.opensearch.cluster.metadata.Metadata.Custom apply(
                    org.opensearch.cluster.metadata.Metadata.Custom part) {
                return meta;
            }
        };
    }


    // --------- Selector POJOs (serializable) ----------
    public static class Selector {
        public final String direction; // "outbound" | "inbound" | "both" | null
        public final NodeSel nodes;    // may be null
        public final ActionSel actions;// may be null

        public Selector(String direction, NodeSel nodes, ActionSel actions) {
            this.direction = direction;
            this.nodes = nodes;
            this.actions = actions;
        }
        public Selector(StreamInput in) throws IOException {
            this.direction = in.readOptionalString();
            this.nodes = in.readBoolean() ? new NodeSel(in) : null;
            this.actions = in.readBoolean() ? new ActionSel(in) : null;
        }
        public void writeTo(StreamOutput out) throws IOException {
            out.writeOptionalString(direction);
            out.writeBoolean(nodes != null);
            if (nodes != null) nodes.writeTo(out);
            out.writeBoolean(actions != null);
            if (actions != null) actions.writeTo(out);
        }
    }

    public static class NodeSel {
        public final List<String> ids;
        public final List<String> names;
        public final List<String> roles;
        public final Map<String,String> attributes;

        public NodeSel(List<String> ids, List<String> names, List<String> roles, Map<String,String> attributes) {
            this.ids = ids; this.names = names; this.roles = roles; this.attributes = attributes;
        }
        public NodeSel(StreamInput in) throws IOException {
            this.ids   = in.readOptionalStringList();
            this.names = in.readOptionalStringList();
            this.roles = in.readOptionalStringList();
            this.attributes = in.readBoolean() ? in.readMap(StreamInput::readString, StreamInput::readString) : null;
        }
        public void writeTo(StreamOutput out) throws IOException {
            out.writeOptionalStringCollection(ids);
            out.writeOptionalStringCollection(names);
            out.writeOptionalStringCollection(roles);
            out.writeBoolean(attributes != null);
            if (attributes != null) out.writeMap(attributes, StreamOutput::writeString, StreamOutput::writeString);
        }
    }

    public static class ActionSel {
        public final List<String> allowGlobs; // null => all
        public ActionSel(List<String> allowGlobs) { this.allowGlobs = allowGlobs; }
        public ActionSel(StreamInput in) throws IOException { this.allowGlobs = in.readOptionalStringList(); }
        public void writeTo(StreamOutput out) throws IOException { out.writeOptionalStringCollection(allowGlobs); }
    }
}
