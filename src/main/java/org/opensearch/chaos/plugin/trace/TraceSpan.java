package org.opensearch.chaos.plugin.trace;

import org.opensearch.core.common.io.stream.*;
import org.opensearch.core.xcontent.*;

import java.io.IOException;

public class TraceSpan implements Writeable, ToXContentObject {
    public final long startMs;         // wall clock
    public final long durationMs;      // may be 0 if in-flight
    public final String direction;     // "outbound" | "inbound"
    public final String action;        // transport action
    public final String srcId, srcName;
    public final String dstId, dstName;
    public final boolean success;
    public final String error;         // nullable

    public TraceSpan(long startMs, long durationMs, String direction, String action,
                     String srcId, String srcName, String dstId, String dstName,
                     boolean success, String error) {
        this.startMs = startMs; this.durationMs = durationMs; this.direction = direction; this.action = action;
        this.srcId = srcId; this.srcName = srcName; this.dstId = dstId; this.dstName = dstName;
        this.success = success; this.error = error;
    }
    public TraceSpan(StreamInput in) throws IOException {
        this.startMs = in.readZLong();
        this.durationMs = in.readZLong();
        this.direction = in.readString();
        this.action = in.readString();
        this.srcId = in.readString(); this.srcName = in.readString();
        this.dstId = in.readString(); this.dstName = in.readString();
        this.success = in.readBoolean();
        this.error = in.readOptionalString();
    }
    @Override public void writeTo(StreamOutput out) throws IOException {
        out.writeZLong(startMs);
        out.writeZLong(durationMs);
        out.writeString(direction);
        out.writeString(action);
        out.writeString(srcId); out.writeString(srcName);
        out.writeString(dstId); out.writeString(dstName);
        out.writeBoolean(success);
        out.writeOptionalString(error);
    }
    @Override public XContentBuilder toXContent(XContentBuilder b, Params p) throws IOException {
        b.startObject();
        b.field("start_ms", startMs);
        b.field("duration_ms", durationMs);
        b.field("direction", direction);
        b.field("action", action);
        b.field("src_id", srcId);   b.field("src_name", srcName);
        b.field("dst_id", dstId);   b.field("dst_name", dstName);
        b.field("success", success);
        if (error != null) b.field("error", error);
        b.endObject();
        return b;
    }
}
