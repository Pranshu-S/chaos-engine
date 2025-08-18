// src/main/java/org/opensearch/chaos/plugin/trace/FetchTracesNodesResponse.java
package org.opensearch.chaos.plugin.trace;

import org.opensearch.action.FailedNodeException;
import org.opensearch.action.support.nodes.BaseNodesResponse;
import org.opensearch.cluster.ClusterName;
import org.opensearch.core.common.io.stream.*;
import org.opensearch.core.xcontent.*;

import java.io.IOException;
import java.util.*;

public class FetchTracesNodesResponse extends BaseNodesResponse<FetchTracesNodeResponse>
        implements ToXContentObject {

    public FetchTracesNodesResponse(StreamInput in) throws IOException { super(in); }
    public FetchTracesNodesResponse(ClusterName name, List<FetchTracesNodeResponse> nodes, List<FailedNodeException> failures) {
        super(name, nodes, failures);
    }

    @Override protected List<FetchTracesNodeResponse> readNodesFrom(StreamInput in) throws IOException {
        return in.readList(FetchTracesNodeResponse::new);
    }
    @Override protected void writeNodesTo(StreamOutput out, List<FetchTracesNodeResponse> nodes) throws IOException {
        out.writeList(nodes);
    }

    @Override public XContentBuilder toXContent(XContentBuilder b, Params p) throws IOException {
        b.startObject();
        b.field("cluster_name", getClusterName().value());
        b.startArray("spans");
        for (FetchTracesNodeResponse n : getNodes()) {
            for (TraceSpan s : n.spans) s.toXContent(b, p);
        }
        b.endArray();
        if (failures() != null && failures().isEmpty() == false) {
            b.startArray("failures");
            for (var f : failures()) {
                b.startObject().field("node_id", f.nodeId()).field("reason", f.getMessage()).endObject();
            }
            b.endArray();
        }
        b.endObject();
        return b;
    }
}
