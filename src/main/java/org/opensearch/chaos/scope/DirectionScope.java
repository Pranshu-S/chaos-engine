/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.scope;

import java.io.IOException;

import org.opensearch.chaos.state.ChaosScope;
import org.opensearch.cluster.node.DiscoveryNode;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.core.xcontent.XContentParser;

/**
 * Defines the traffic direction for chaos injection: inbound, outbound, both, or null
 * (unspecified).
 */
public class DirectionScope extends ChaosScope {

    private String direction;

    public DirectionScope(StreamInput in) throws IOException {
        this.direction = in.readOptionalString();
    }

    public DirectionScope(XContentParser parser) throws IOException {
        while (parser.nextToken() != XContentParser.Token.END_OBJECT) {
            String fieldName = parser.currentName();
            parser.nextToken();
            if ("direction".equals(fieldName)) {
                this.direction = parser.text();
            } else {
                parser.skipChildren();
            }
        }
    }

    @Override
    protected void writeInner(StreamOutput out) throws IOException {
        out.writeOptionalString(direction);
    }

    @Override
    protected ScopeType getChaosScopeType() {
        return ScopeType.DIRECTION;
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder b, Params p) throws IOException {
        b.startObject();
        if (direction != null) {
            b.field("direction", direction);
        }
        b.endObject();
        return b;
    }

    @Override
    public boolean matches(String action, DiscoveryNode node, String blobs) {
        if (direction == null) return true;
        switch (direction) {
            case "outbound":
                return true;
            default:
                return false;
        }
    }
}
