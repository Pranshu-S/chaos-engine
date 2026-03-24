/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.transport;

import java.io.IOException;

import org.opensearch.core.action.ActionResponse;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.xcontent.ToXContentObject;
import org.opensearch.core.xcontent.XContentBuilder;

public class PutChaosRuleResponse extends ActionResponse implements ToXContentObject {

    private final String id;
    private final long expiresAt;

    public PutChaosRuleResponse(String id, long expiresAt) {
        this.id = id;
        this.expiresAt = expiresAt;
    }

    public PutChaosRuleResponse(StreamInput in) throws IOException {
        this.id = in.readString();
        this.expiresAt = in.readZLong();
    }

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

    public String getId() {
        return id;
    }
}
