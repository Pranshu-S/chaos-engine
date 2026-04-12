/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.blob;

import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

import org.opensearch.chaos.state.ChaosScope;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.core.xcontent.XContentParser;

/**
 * Scope that targets blob store operations. Filters chaos injection by blob name substrings and
 * operation type (read, write, delete).
 */
public class BlobScope extends ChaosScope {

    private static final String BLOBS_FIELD = "blobs";
    private static final String OPERATIONS_FIELD = "operations";

    /** Blob name substrings to match against. If null or empty, matches all blobs. */
    private List<String> blobs;

    /** Allowed operations ("read", "write", "delete"). If null or empty, matches all operations. */
    private List<String> operations;

    public BlobScope(List<String> blobs, List<String> operations) {
        this.blobs = blobs;
        this.operations = operations;
    }

    public BlobScope(StreamInput in) throws IOException {
        this.blobs = in.readOptionalStringList();
        this.operations = in.readOptionalStringList();
    }

    public BlobScope(XContentParser parser) throws IOException {
        while (parser.nextToken() != XContentParser.Token.END_OBJECT) {
            String fieldName = parser.currentName();
            parser.nextToken();
            if (BLOBS_FIELD.equals(fieldName)) {
                this.blobs =
                        parser.list().stream().map(Object::toString).collect(Collectors.toList());
            } else if (OPERATIONS_FIELD.equals(fieldName)) {
                this.operations =
                        parser.list().stream().map(Object::toString).collect(Collectors.toList());
            } else {
                throw new IllegalArgumentException(
                        "Unknown field [" + fieldName + "] in BlobScope");
            }
        }
    }

    @Override
    protected void writeInner(StreamOutput out) throws IOException {
        out.writeOptionalStringCollection(blobs);
        out.writeOptionalStringCollection(operations);
    }

    @Override
    protected ScopeType getChaosScopeType() {
        return ScopeType.BLOB;
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder b, Params p) throws IOException {
        b.startObject();
        if (blobs != null) b.field(BLOBS_FIELD, blobs);
        if (operations != null) b.field(OPERATIONS_FIELD, operations);
        b.endObject();
        return b;
    }

    /**
     * Returns {@code true} if the given blob name matches this scope. Matches if {@code blobs} is
     * null/empty (wildcard) or if the blob name contains any of the configured substrings.
     */
    public boolean blobFilter(String blobName) {
        if (this.blobs == null || this.blobs.isEmpty()) return true;
        for (String blob : this.blobs) {
            if (blobName.contains(blob)) return true;
        }
        return false;
    }

    /**
     * Returns {@code true} if the given operation matches this scope. Matches if {@code operations}
     * is null/empty (wildcard) or if the operation is contained in the configured list.
     */
    public boolean matchesOperation(String operation) {
        if (this.operations == null || this.operations.isEmpty()) return true;
        return this.operations.contains(operation);
    }
}
