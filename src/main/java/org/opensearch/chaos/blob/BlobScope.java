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
import org.opensearch.cluster.node.DiscoveryNode;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.core.xcontent.XContentParser;

public class BlobScope extends ChaosScope {

    private List<String> blobs;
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
            if ("blobs".equals(fieldName)) {
                this.blobs =
                        parser.list().stream().map(Object::toString).collect(Collectors.toList());
            } else if ("operations".equals(fieldName)) {
                this.operations =
                        parser.list().stream().map(Object::toString).collect(Collectors.toList());
            } else {
                parser.skipChildren();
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
        if (blobs != null) b.field("blobs", blobs);
        if (operations != null) b.field("operations", operations);
        b.endObject();
        return b;
    }

    public boolean matchesBlob(String blobName) {
        if (this.blobs == null || this.blobs.isEmpty()) return true;
        for (String bucket : this.blobs) {
            if (blobName.contains(bucket)) return true;
        }
        return false;
    }

    public boolean matchesOperation(String operation) {
        if (this.operations == null || this.operations.isEmpty()) return true;
        return this.operations.contains(operation);
    }

    @Override
    public boolean matches(String action, DiscoveryNode node, String blobs) {
        if (blobs == null) return true;
        return matchesBlob(blobs);
    }
}
