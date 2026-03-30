package org.opensearch.chaos.blob;

import org.opensearch.chaos.state.ChaosScope;
import org.opensearch.cluster.node.DiscoveryNode;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.core.xcontent.XContentParser;

import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;


// Bucket scoped maybe routing table or manifest file scoped too

//Currently only files scoped not bucket scoped can target specific blobs like manifest, metadata, index_routing

public class BlobScope extends ChaosScope {

    private List<String> buckets;
    private List<String> operations;

    public BlobScope (List<String> buckets, List<String> operations)
    {
        this.buckets = buckets;
        this.operations = operations;
    }

    public BlobScope (StreamInput in) throws IOException{
        this.buckets = in.readOptionalStringList();
        this.operations = in.readOptionalStringList();
    }

    public BlobScope(XContentParser parser) throws IOException {
        while (parser.nextToken() != XContentParser.Token.END_OBJECT) {
            String fieldName = parser.currentName();
            parser.nextToken();
            if ("blobs".equals(fieldName)) {
                this.buckets = parser.list().stream().map(Object::toString).collect(Collectors.toList());
            }
            else if ("operations".equals(fieldName)){
                this.operations = parser.list().stream().map(Object::toString).collect(Collectors.toList());
            } else {
                parser.skipChildren();
            }
        }
    }

    @Override
    protected void writeInner(StreamOutput out) throws IOException {
        out.writeOptionalStringCollection(buckets);
        out.writeOptionalStringCollection(operations);
    }

    @Override
    protected ScopeType getChaosScopeType() {
        return ScopeType.BLOB;
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder b, Params p) throws IOException {
        b.startObject();
        if (buckets != null) b.field("buckets", buckets);
        if (operations != null) b.field("operations", operations);
        b.endObject();
        return b;
    }

    public boolean matchesBlob(String blobName) {
        if (this.buckets == null || this.buckets.isEmpty()) return true;
        for (String bucket : this.buckets) {
            if (blobName.contains(bucket)) return true;
        }
        return false;
    }

    public boolean matchesOperation(String operation) {
        if (this.operations == null || this.operations.isEmpty()) return true;
        return this.operations.contains(operation);
    }

    @Override
    public boolean matches(String action, DiscoveryNode node, String buckets) {
        if (buckets == null) return true;
        return matchesBlob(buckets);
    }
}
