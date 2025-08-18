package org.opensearch.chaos.plugin.trace;

import org.opensearch.action.support.nodes.BaseNodesRequest;
import org.opensearch.core.common.io.stream.*;

import java.io.IOException;

public class FetchTracesRequest extends BaseNodesRequest<FetchTracesRequest> {
    public long windowMs;           // look-back from now
    public int  limit;              // per-node cap
    public String actionGlob;       // optional
    public String direction;        // optional
    public String nodeFilter;       // optional id/name

    public FetchTracesRequest() { super((String[]) null); }
    public FetchTracesRequest(StreamInput in) throws IOException {
        super(in);
        windowMs = in.readVLong();
        limit = in.readVInt();
        actionGlob = in.readOptionalString();
        direction = in.readOptionalString();
        nodeFilter = in.readOptionalString();
    }
    @Override public void writeTo(StreamOutput out) throws IOException {
        super.writeTo(out);
        out.writeVLong(windowMs);
        out.writeVInt(limit);
        out.writeOptionalString(actionGlob);
        out.writeOptionalString(direction);
        out.writeOptionalString(nodeFilter);
    }
}
