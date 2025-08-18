package org.opensearch.chaos.plugin.trace;

import org.opensearch.action.support.nodes.BaseNodeRequest;
import org.opensearch.core.common.io.stream.*;

import java.io.IOException;

public class FetchTracesNodeRequest extends BaseNodeRequest {
    public long sinceMs;
    public int limit;
    public String actionGlob, direction, nodeFilter;

    public FetchTracesNodeRequest() { super(); }
    public FetchTracesNodeRequest(long sinceMs, int limit, String actionGlob, String direction, String nodeFilter) {
        this.sinceMs = sinceMs; this.limit = limit; this.actionGlob = actionGlob; this.direction = direction; this.nodeFilter = nodeFilter;
    }
    public FetchTracesNodeRequest(StreamInput in) throws IOException {
        super(in);
        sinceMs = in.readZLong();
        limit = in.readVInt();
        actionGlob = in.readOptionalString();
        direction = in.readOptionalString();
        nodeFilter = in.readOptionalString();
    }
    @Override public void writeTo(StreamOutput out) throws IOException {
        super.writeTo(out);
        out.writeZLong(sinceMs);
        out.writeVInt(limit);
        out.writeOptionalString(actionGlob);
        out.writeOptionalString(direction);
        out.writeOptionalString(nodeFilter);
    }
}
