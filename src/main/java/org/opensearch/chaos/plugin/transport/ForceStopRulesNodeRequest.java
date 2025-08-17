package org.opensearch.chaos.plugin.transport;

import org.opensearch.action.support.nodes.BaseNodeRequest;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class ForceStopRulesNodeRequest extends BaseNodeRequest {

    private List<String> ids;

    /** no-arg ctor required by the transport framework */
    public ForceStopRulesNodeRequest() {
        super();
        this.ids = List.of(); // null-safe default
    }

    /** convenience ctor used by the coordinator when fanning out */
    public ForceStopRulesNodeRequest(List<String> ids) {
        super();
        this.ids = (ids == null) ? List.of() : List.copyOf(ids);
    }

    public ForceStopRulesNodeRequest(StreamInput in) throws IOException {
        super(in);
        int n = in.readVInt();
        List<String> tmp = new ArrayList<>(n);
        for (int i = 0; i < n; i++) tmp.add(in.readString());
        this.ids = List.copyOf(tmp);
    }

    public List<String> ids() { return ids; }

    @Override
    public void writeTo(StreamOutput out) throws IOException {
        super.writeTo(out);
        List<String> safe = (ids == null) ? List.of() : ids;
        out.writeVInt(safe.size());
        for (String s : safe) out.writeString(s);
    }
}
