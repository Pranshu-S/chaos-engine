// src/main/java/org/opensearch/chaos/plugin/trace/FetchTracesNodeResponse.java
package org.opensearch.chaos.plugin.trace;

import org.opensearch.action.support.nodes.BaseNodeResponse;
import org.opensearch.cluster.node.DiscoveryNode;
import org.opensearch.core.common.io.stream.*;

import java.io.IOException;
import java.util.List;

public class FetchTracesNodeResponse extends BaseNodeResponse {
    public final java.util.List<TraceSpan> spans;

    public FetchTracesNodeResponse(DiscoveryNode node, List<TraceSpan> spans) {
        super(node); this.spans = spans;
    }
    public FetchTracesNodeResponse(StreamInput in) throws IOException {
        super(in);
        this.spans = in.readList(TraceSpan::new);
    }
    @Override public void writeTo(StreamOutput out) throws IOException {
        super.writeTo(out);
        out.writeList(spans);
    }
}
