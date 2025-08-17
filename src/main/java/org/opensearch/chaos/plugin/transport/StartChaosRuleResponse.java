package org.opensearch.chaos.plugin.transport;

import org.opensearch.core.action.ActionResponse;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.xcontent.ToXContentObject;
import org.opensearch.core.xcontent.XContentBuilder;

import java.io.IOException;

public class StartChaosRuleResponse extends ActionResponse implements ToXContentObject {

    private String id;
    private long expiresAt;

    public StartChaosRuleResponse(String id, long expiresAt) {
        this.id = id; this.expiresAt = expiresAt;
    }

    public StartChaosRuleResponse(StreamInput in) throws IOException {
        this.id = in.readString();
        this.expiresAt = in.readZLong();
    }

    public String getId() { return id; }
    public long getExpiresAt() { return expiresAt; }

    @Override
    public void writeTo(StreamOutput out) throws IOException {
        out.writeString(id);
        out.writeZLong(expiresAt);
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder b, Params p) throws IOException {
        b.startObject();
        b.field("id", id);
        b.field("expires_at", expiresAt);
        b.endObject();
        return b;
    }
}
