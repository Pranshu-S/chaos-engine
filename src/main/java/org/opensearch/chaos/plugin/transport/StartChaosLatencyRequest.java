package org.opensearch.chaos.plugin.transport;

import org.opensearch.action.ActionRequestValidationException;
import org.opensearch.action.support.clustermanager.ClusterManagerNodeRequest;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.opensearch.action.ValidateActions.addValidationError;

public class StartChaosLatencyRequest extends ClusterManagerNodeRequest<StartChaosLatencyRequest> {

    private long delayMs;
    private long durationMs;

    // new: optional selector parts
    private String direction;                 // nullable
    private List<String> nodeIds, nodeNames, nodeRoles;  // nullable
    private Map<String,String> nodeAttrs;     // nullable
    private List<String> actionGlobs;         // nullable

    public StartChaosLatencyRequest(long delayMs, long durationMs) {
        this.delayMs = delayMs;
        this.durationMs = durationMs;
    }

    public StartChaosLatencyRequest(StreamInput in) throws IOException {
        super(in);
        this.delayMs = in.readVLong();
        this.durationMs = in.readVLong();
        this.direction = in.readOptionalString();
        this.nodeIds = in.readOptionalStringList();
        this.nodeNames = in.readOptionalStringList();
        this.nodeRoles = in.readOptionalStringList();
        this.nodeAttrs = in.readBoolean() ? in.readMap(StreamInput::readString, StreamInput::readString) : null;
        this.actionGlobs = in.readOptionalStringList();
    }

    // getters/setters (only getters needed if you build via parser)
    public long getDelayMs() { return delayMs; }
    public long getDurationMs() { return durationMs; }
    public String getDirection() { return direction; }
    public List<String> getNodeIds() { return nodeIds; }
    public List<String> getNodeNames() { return nodeNames; }
    public List<String> getNodeRoles() { return nodeRoles; }
    public Map<String, String> getNodeAttrs() { return nodeAttrs; }
    public List<String> getActionGlobs() { return actionGlobs; }

    public void setDirection(String d) { this.direction = d; }
    public void setNodeIds(List<String> v) { this.nodeIds = v; }
    public void setNodeNames(List<String> v) { this.nodeNames = v; }
    public void setNodeRoles(List<String> v) { this.nodeRoles = v; }
    public void setNodeAttrs(Map<String,String> v) { this.nodeAttrs = v; }
    public void setActionGlobs(List<String> v) { this.actionGlobs = v; }

    @Override
    public ActionRequestValidationException validate() {
        ActionRequestValidationException e = null;
        if (delayMs < 0)      e = addValidationError("delay_ms must be >= 0", e);
        if (durationMs <= 0)  e = addValidationError("duration_ms must be > 0", e);
        if (direction != null && !(direction.equals("outbound") || direction.equals("inbound") || direction.equals("both"))) {
            e = addValidationError("selector.direction must be one of outbound|inbound|both", e);
        }
        return e;
    }

    @Override
    public void writeTo(StreamOutput out) throws IOException {
        super.writeTo(out);
        out.writeVLong(delayMs);
        out.writeVLong(durationMs);
        out.writeOptionalString(direction);
        out.writeOptionalStringCollection(nodeIds);
        out.writeOptionalStringCollection(nodeNames);
        out.writeOptionalStringCollection(nodeRoles);
        out.writeBoolean(nodeAttrs != null);
        if (nodeAttrs != null) out.writeMap(nodeAttrs, StreamOutput::writeString, StreamOutput::writeString);
        out.writeOptionalStringCollection(actionGlobs);
    }
}
