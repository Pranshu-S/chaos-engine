package org.opensearch.chaos.plugin.transport;

import org.opensearch.action.FailedNodeException;
import org.opensearch.action.support.nodes.BaseNodesResponse;
import org.opensearch.cluster.ClusterName;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.xcontent.ToXContentObject;
import org.opensearch.core.xcontent.XContentBuilder;

import java.io.IOException;
import java.util.List;

public class ForceStopRulesResponse extends BaseNodesResponse<ForceStopRulesNodeResponse>
        implements ToXContentObject {

    public ForceStopRulesResponse(StreamInput in) throws IOException {
        super(in);
    }

    public ForceStopRulesResponse(ClusterName clusterName,
                                  List<ForceStopRulesNodeResponse> nodes,
                                  List<FailedNodeException> failures) {
        super(clusterName, nodes, failures);
    }

    @Override
    protected List<ForceStopRulesNodeResponse> readNodesFrom(StreamInput in) throws IOException {
        return in.readList(ForceStopRulesNodeResponse::new);
    }

    @Override
    protected void writeNodesTo(StreamOutput out,
                                List<ForceStopRulesNodeResponse> nodes) throws IOException {
        out.writeList(nodes);
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder b, Params params) throws IOException {
        b.startObject();
        b.field("cluster_name", getClusterName().value());

        b.startArray("nodes");
        for (ForceStopRulesNodeResponse n : getNodes()) {
            b.startObject();
            b.field("node_id",   n.getNode().getId());
            b.field("node_name", n.getNode().getName());
            b.field("suppressed_count", n.suppressedCount());
            b.endObject();
        }
        b.endArray();

        if (failures() != null && failures().isEmpty() == false) {
            b.startArray("failures");
            for (FailedNodeException f : failures()) {
                b.startObject();
                b.field("node_id", f.nodeId());
                b.field("reason",  f.getMessage());
                b.endObject();
            }
            b.endArray();
        }

        b.endObject();
        return b;
    }
}
