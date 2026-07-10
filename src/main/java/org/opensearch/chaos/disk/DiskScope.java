/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.disk;

import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

import org.opensearch.chaos.state.ChaosScope;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.core.xcontent.XContentParser;

/**
 * Scope that targets disk/IO operations. Filters chaos injection by operation type (merge, flush,
 * fsync, read).
 */
public class DiskScope extends ChaosScope {

    private static final String DURING_FIELD = "during";

    /** Operations to target ("merge", "flush", "fsync", "read"). If null/empty, matches all. */
    private List<String> during;

    public DiskScope(List<String> during) {
        this.during = during;
    }

    public DiskScope(StreamInput in) throws IOException {
        this.during = in.readOptionalStringList();
    }

    public DiskScope(XContentParser parser) throws IOException {
        while (parser.nextToken() != XContentParser.Token.END_OBJECT) {
            String fieldName = parser.currentName();
            parser.nextToken();
            if (DURING_FIELD.equals(fieldName)) {
                this.during =
                        parser.list().stream().map(Object::toString).collect(Collectors.toList());
            } else {
                throw new IllegalArgumentException(
                        "Unknown field [" + fieldName + "] in DiskScope");
            }
        }
    }

    @Override
    protected void writeInner(StreamOutput out) throws IOException {
        out.writeOptionalStringCollection(during);
    }

    @Override
    protected ScopeType getChaosScopeType() {
        return ScopeType.DISK;
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder b, Params p) throws IOException {
        b.startObject();
        if (during != null) b.field(DURING_FIELD, during);
        b.endObject();
        return b;
    }

    /**
     * Returns {@code true} if the given operation matches this scope. Matches if {@code during} is
     * null/empty (wildcard) or if the operation is contained in the configured list.
     */
    public boolean matchesOperation(String operation) {
        if (this.during == null || this.during.isEmpty()) return true;
        return this.during.contains(operation);
    }
}
