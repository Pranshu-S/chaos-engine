package org.opensearch.chaos.plugin.transport;

import org.opensearch.core.action.ActionResponse;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.xcontent.ToXContentObject;
import org.opensearch.core.xcontent.XContentBuilder;

import java.io.IOException;

public class StartChaosLatencyResponse extends ActionResponse implements ToXContentObject {

    private final long delayMs;
    private final long expiresAt;

    public StartChaosLatencyResponse(long delayMs, long expiresAt) {
        this.delayMs = delayMs;
        this.expiresAt = expiresAt;
    }

    public StartChaosLatencyResponse(StreamInput in) throws IOException {
        super(in); // okay to call; constructor exists and is no-op
        this.delayMs = in.readVLong();
        this.expiresAt = in.readZLong();
    }

    public long getDelayMs()   { return delayMs; }
    public long getExpiresAt() { return expiresAt; }

    @Override
    public void writeTo(StreamOutput out) throws IOException {
        // DO NOT call super.writeTo(out); it's abstract on ActionResponse
        out.writeVLong(delayMs);
        out.writeZLong(expiresAt);
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder b, Params params) throws IOException {
        b.startObject();
        b.field("delay_ms", delayMs);
        b.field("expires_at", expiresAt);
        b.endObject();
        return b;
    }
}
