package org.opensearch.chaos.plugin.transport;

import org.opensearch.action.support.nodes.BaseNodesRequest;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class ForceStopRulesRequest extends BaseNodesRequest<ForceStopRulesRequest> {

    private List<String> ids;

    /** broadcast to all nodes */
    public ForceStopRulesRequest(List<String> ids) {
        super((String[]) null);
        this.ids = ids == null ? List.of() : List.copyOf(ids);
    }

    public ForceStopRulesRequest(StreamInput in) throws IOException {
        super(in);
        int n = in.readVInt();
        List<String> tmp = new ArrayList<>(n);
        for (int i=0;i<n;i++) tmp.add(in.readString());
        this.ids = List.copyOf(tmp);
    }

    public List<String> ids() { return ids; }

    @Override
    public void writeTo(StreamOutput out) throws IOException {
        super.writeTo(out);
        out.writeVInt(ids.size());
        for (String s : ids) out.writeString(s);
    }
}
