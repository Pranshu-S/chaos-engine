package org.opensearch.chaos.plugin.state;

import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.common.io.stream.Writeable;
import org.opensearch.core.xcontent.ToXContentFragment;
import org.opensearch.core.xcontent.XContentBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class ChaosRule implements Writeable, ToXContentFragment {

    public enum Status { ENABLED, DISABLED }
    public enum EffectType { LATENCY, DROP, BLOCK, THROTTLE }

    public static final class LatencyEffect implements Writeable, ToXContentFragment {
        public final long delayMs;       // fixed
        public final Long jitterMs;      // optional (null = none)
        public final Double sample;      // optional (0..1, null = 1.0)

        public LatencyEffect(long delayMs, Long jitterMs, Double sample) {
            this.delayMs = delayMs; this.jitterMs = jitterMs; this.sample = sample;
        }
        public LatencyEffect(StreamInput in) throws IOException {
            this.delayMs = in.readVLong();
            this.jitterMs = in.readBoolean() ? in.readVLong() : null;
            this.sample  = in.readBoolean() ? in.readDouble() : null;
        }
        @Override public void writeTo(StreamOutput out) throws IOException {
            out.writeVLong(delayMs);
            out.writeBoolean(jitterMs != null); if (jitterMs != null) out.writeVLong(jitterMs);
            out.writeBoolean(sample  != null); if (sample  != null) out.writeDouble(sample);
        }
        @Override public XContentBuilder toXContent(XContentBuilder b, Params p) throws IOException {
            b.startObject();
            b.field("type", "latency");
            b.field("delay_ms", delayMs);
            if (jitterMs != null) b.field("jitter_ms", jitterMs);
            if (sample  != null) b.field("sample", sample);
            b.endObject();
            return b;
        }
    }

    public static final class Effect implements Writeable, ToXContentFragment {
        public final EffectType type;
        public final LatencyEffect latency; // only when type=LATENCY
        public Effect(EffectType type, LatencyEffect latency) {
            this.type = type; this.latency = latency;
        }
        public Effect(StreamInput in) throws IOException {
            this.type = EffectType.valueOf(in.readString());
            this.latency = (this.type == EffectType.LATENCY) ? new LatencyEffect(in) : null;
        }
        @Override public void writeTo(StreamOutput out) throws IOException {
            out.writeString(type.name());
            if (type == EffectType.LATENCY) latency.writeTo(out);
        }
        @Override public XContentBuilder toXContent(XContentBuilder b, Params p) throws IOException {
            if (type == EffectType.LATENCY) return latency.toXContent(b, p);
            // DROP/BLOCK placeholders for now:
            b.startObject(); b.field("type", type.name().toLowerCase()); b.endObject(); return b;
        }
        /** for idempotency hashing */
        public String canonical() {
            if (type == EffectType.LATENCY) {
                return "latency:" + latency.delayMs + ":" + (latency.jitterMs==null?0:latency.jitterMs) + ":" + (latency.sample==null?1.0:latency.sample);
            }
            return type.name().toLowerCase();
        }
    }

    /** Node/action selector (same semantics as your beta) */
    public static final class Selector implements Writeable, ToXContentFragment {
        public final String direction; // null | outbound | inbound | both
        public final NodeSel nodes;    // may be null
        public final ActionSel actions;// may be null

        public Selector(String direction, NodeSel nodes, ActionSel actions) {
            this.direction = direction; this.nodes = nodes; this.actions = actions;
        }
        public Selector(StreamInput in) throws IOException {
            this.direction = in.readOptionalString();
            this.nodes = in.readBoolean() ? new NodeSel(in) : null;
            this.actions = in.readBoolean() ? new ActionSel(in) : null;
        }
        @Override public void writeTo(StreamOutput out) throws IOException {
            out.writeOptionalString(direction);
            out.writeBoolean(nodes != null);   if (nodes   != null) nodes.writeTo(out);
            out.writeBoolean(actions != null); if (actions != null) actions.writeTo(out);
        }
        @Override public XContentBuilder toXContent(XContentBuilder b, Params p) throws IOException {
            b.startObject();
            if (direction != null) b.field("direction", direction);
            if (nodes != null)  { b.field("nodes"); nodes.toXContent(b, p); }
            if (actions != null){ b.field("actions"); actions.toXContent(b, p); }
            b.endObject(); return b;
        }
        public String canonical() {
            return "dir:" + Objects.toString(direction,"") + ";N:" + (nodes==null?"":nodes.canonical()) + ";A:" + (actions==null?"":actions.canonical());
        }
    }

    public static final class NodeSel implements Writeable, ToXContentFragment {
        public final List<String> ids, names, roles;
        public final Map<String,String> attributes;
        public NodeSel(List<String> ids, List<String> names, List<String> roles, Map<String,String> attrs) {
            this.ids=ids; this.names=names; this.roles=roles; this.attributes=attrs;
        }
        public NodeSel(StreamInput in) throws IOException {
            this.ids   = in.readOptionalStringList();
            this.names = in.readOptionalStringList();
            this.roles = in.readOptionalStringList();
            this.attributes = in.readBoolean() ? in.readMap(StreamInput::readString, StreamInput::readString) : null;
        }
        @Override public void writeTo(StreamOutput out) throws IOException {
            out.writeOptionalStringCollection(ids);
            out.writeOptionalStringCollection(names);
            out.writeOptionalStringCollection(roles);
            out.writeBoolean(attributes != null);
            if (attributes != null) out.writeMap(attributes, StreamOutput::writeString, StreamOutput::writeString);
        }
        @Override public XContentBuilder toXContent(XContentBuilder b, Params p) throws IOException {
            b.startObject();
            if (ids   != null) b.field("ids", ids);
            if (names != null) b.field("names", names);
            if (roles != null) b.field("roles", roles);
            if (attributes != null) b.field("attributes", attributes);
            b.endObject(); return b;
        }
        public String canonical() {
            return "ids:" + Objects.toString(ids,"") + ";names:" + Objects.toString(names,"") + ";roles:" + Objects.toString(roles,"") + ";attrs:" + Objects.toString(attributes,"");
        }
    }

    public static final class ActionSel implements Writeable, ToXContentFragment {
        public final List<String> allowGlobs; // null => all
        public ActionSel(List<String> allowGlobs) { this.allowGlobs=allowGlobs; }
        public ActionSel(StreamInput in) throws IOException { this.allowGlobs = in.readOptionalStringList(); }
        @Override public void writeTo(StreamOutput out) throws IOException { out.writeOptionalStringCollection(allowGlobs); }
        @Override public XContentBuilder toXContent(XContentBuilder b, Params p) throws IOException {
            b.startObject(); if (allowGlobs != null) b.field("allow_globs", allowGlobs); b.endObject(); return b;
        }
        public String canonical() { return "allow:" + Objects.toString(allowGlobs,""); }
    }

    // -------- Rule fields --------
    public final String  id;         // hex hash (content hash)
    public final long    createdAt;  // epoch ms
    public final String  createdBy;  // optional
    public final long    expiresAt;  // epoch ms
    public final Status  status;     // ENABLED/DISABLED
    public final Effect  effect;
    public final Selector selector;

    public ChaosRule(String id, long createdAt, String createdBy, long expiresAt, Status status, Effect effect, Selector selector) {
        this.id=id; this.createdAt=createdAt; this.createdBy=createdBy; this.expiresAt=expiresAt; this.status=status; this.effect=effect; this.selector=selector;
    }

    public ChaosRule(StreamInput in) throws IOException {
        this.id         = in.readString();
        this.createdAt  = in.readZLong();
        this.createdBy  = in.readOptionalString();
        this.expiresAt  = in.readZLong();
        this.status     = Status.valueOf(in.readString());
        this.effect     = new Effect(in);
        this.selector   = in.readBoolean() ? new Selector(in) : null;
    }

    @Override public void writeTo(StreamOutput out) throws IOException {
        out.writeString(id);
        out.writeZLong(createdAt);
        out.writeOptionalString(createdBy);
        out.writeZLong(expiresAt);
        out.writeString(status.name());
        effect.writeTo(out);
        out.writeBoolean(selector != null); if (selector != null) selector.writeTo(out);
    }

    @Override public XContentBuilder toXContent(XContentBuilder b, Params p) throws IOException {
        b.startObject();
        b.field("id", id);
        b.field("created_at", createdAt);
        if (createdBy != null) b.field("created_by", createdBy);
        b.field("expires_at", expiresAt);
        b.field("status", status.name().toLowerCase());
        b.field("effect"); effect.toXContent(b, p);
        if (selector != null) { b.field("selector"); selector.toXContent(b, p); }
        b.endObject(); return b;
    }

    /** deterministic, excludes TTL/created_* (idempotency on "same payload") */
    public static String computeId(Effect effect, Selector selector) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            String canonical = effect.canonical() + "|" + (selector == null ? "" : selector.canonical());
            byte[] h = md.digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h, 0, 12); // short, stable
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
