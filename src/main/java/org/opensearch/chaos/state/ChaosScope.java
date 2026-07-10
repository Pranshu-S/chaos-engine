/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.state;

import java.io.IOException;

import org.opensearch.chaos.blob.BlobScope;
import org.opensearch.chaos.disk.DiskScope;
import org.opensearch.chaos.scope.ActionScope;
import org.opensearch.chaos.scope.DirectionScope;
import org.opensearch.chaos.scope.IndexScope;
import org.opensearch.chaos.scope.NodeScope;
import org.opensearch.cluster.node.DiscoveryNode;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.common.io.stream.Writeable;
import org.opensearch.core.xcontent.ToXContentFragment;
import org.opensearch.core.xcontent.XContentParser;
import org.opensearch.core.xcontent.XContentParserUtils;

/**
 * Base abstraction for chaos scopes that define where a chaos experiment should apply (nodes,
 * actions, directions, etc).
 */
public abstract class ChaosScope implements Writeable, ToXContentFragment {

    public enum ScopeType {
        DIRECTION,
        NODE,
        ACTION,
        BLOB,
        INDEX,
        DISK
    }

    protected abstract void writeInner(StreamOutput out) throws IOException;

    protected abstract ScopeType getChaosScopeType();

    @Override
    public void writeTo(StreamOutput out) throws IOException {
        out.writeString(getChaosScopeType().name());
        writeInner(out);
    }

    public static ChaosScope readFrom(StreamInput in) throws IOException {
        ScopeType type = ScopeType.valueOf(in.readString());
        switch (type) {
            case DIRECTION:
                return new DirectionScope(in);
            case NODE:
                return new NodeScope(in);
            case ACTION:
                return new ActionScope(in);
            case BLOB:
                return new BlobScope(in);
            case INDEX:
                return new IndexScope(in);
            case DISK:
                return new DiskScope(in);
            default:
                throw new IllegalArgumentException("Unknown scope type: " + type);
        }
    }

    /**
     * Determines if this scope applies to the given request context.
     *
     * @param action The transport action name (e.g., "indices:data/write/bulk").
     * @param node The target node for the request.
     * @return true if this scope matches the request, false otherwise.
     */
    public boolean matches(String action, DiscoveryNode node) {
        return false;
    }

    public static ChaosScope parse(XContentParser parser) throws IOException {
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

        if (typeName == null) throw new IllegalArgumentException("[scope.type] is required");

        ScopeType scopeType = ScopeType.valueOf(typeName.toUpperCase(java.util.Locale.ROOT));
        switch (scopeType) {
            case DIRECTION:
                return new DirectionScope(parser);
            case NODE:
                return new NodeScope(parser);
            case ACTION:
                return new ActionScope(parser);
            case BLOB:
                return new BlobScope(parser);
            case INDEX:
                return new IndexScope(parser);
            case DISK:
                return new DiskScope(parser);
            default:
                throw new IllegalArgumentException("Unknown experiment type: " + scopeType);
        }
    }
}
