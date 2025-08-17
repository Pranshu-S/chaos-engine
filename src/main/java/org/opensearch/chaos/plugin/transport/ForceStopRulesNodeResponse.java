package org.opensearch.chaos.plugin.transport;

import org.opensearch.action.support.nodes.BaseNodeResponse;
import org.opensearch.cluster.node.DiscoveryNode;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;

import java.io.IOException;

public class ForceStopRulesNodeResponse extends BaseNodeResponse {

    private int suppressedCount;

    public ForceStopRulesNodeResponse(DiscoveryNode node, int suppressedCount) {
        super(node);
        this.suppressedCount = suppressedCount;
    }

    public ForceStopRulesNodeResponse(StreamInput in) throws IOException {
        super(in);
        this.suppressedCount = in.readVInt();
    }

    public int suppressedCount() { return suppressedCount; }

    @Override
    public void writeTo(StreamOutput out) throws IOException {
        super.writeTo(out);
        out.writeVInt(suppressedCount);
    }
}
