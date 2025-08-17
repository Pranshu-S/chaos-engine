package org.opensearch.chaos.plugin.transport;

import org.opensearch.action.ActionRequestValidationException;
import org.opensearch.action.support.clustermanager.ClusterManagerNodeRequest;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.opensearch.action.ValidateActions.addValidationError;

public class StartChaosRuleRequest extends ClusterManagerNodeRequest<StartChaosRuleRequest> {

    // effect: latency (MVP)
    private long delayMs;
    private long durationMs;

    // selector
    private String direction;                 // nullable: outbound|inbound|both
    private List<String> nodeIds, nodeNames, nodeRoles; // nullable
    private Map<String,String> nodeAttrs;     // nullable
    private List<String> actionGlobs;         // nullable

    // meta
    private String createdBy;                 // optional

    public static StartChaosRuleRequest latency(
            long delayMs, long durationMs, String direction,
            List<String> nodeIds, List<String> nodeNames, List<String> nodeRoles,
            Map<String,String> nodeAttrs, List<String> actionGlobs, String createdBy) {
        StartChaosRuleRequest r = new StartChaosRuleRequest(delayMs, durationMs);
        r.direction = direction;
        r.nodeIds = nodeIds; r.nodeNames = nodeNames; r.nodeRoles = nodeRoles;
        r.nodeAttrs = nodeAttrs; r.actionGlobs = actionGlobs;
        r.createdBy = createdBy;
        return r;
    }

    public StartChaosRuleRequest(long delayMs, long durationMs) {
        this.delayMs = delayMs;
        this.durationMs = durationMs;
    }

    public StartChaosRuleRequest(StreamInput in) throws IOException {
        super(in);
        this.delayMs    = in.readVLong();
        this.durationMs = in.readVLong();
        this.direction  = in.readOptionalString();
        this.nodeIds    = in.readOptionalStringList();
        this.nodeNames  = in.readOptionalStringList();
        this.nodeRoles  = in.readOptionalStringList();
        this.nodeAttrs  = in.readBoolean() ? in.readMap(StreamInput::readString, StreamInput::readString) : null;
        this.actionGlobs= in.readOptionalStringList();
        this.createdBy  = in.readOptionalString();
    }

    public long getDelayMs() { return delayMs; }
    public long getDurationMs() { return durationMs; }
    public String getDirection() { return direction; }
    public List<String> getNodeIds() { return nodeIds; }
    public List<String> getNodeNames() { return nodeNames; }
    public List<String> getNodeRoles() { return nodeRoles; }
    public Map<String, String> getNodeAttrs() { return nodeAttrs; }
    public List<String> getActionGlobs() { return actionGlobs; }
    public String getCreatedBy() { return createdBy; }

    @Override
    public ActionRequestValidationException validate() {
        ActionRequestValidationException e = null;
        if (delayMs < 0)     e = addValidationError("effect.delay_ms must be >= 0", e);
        if (durationMs <= 0) e = addValidationError("duration_ms must be > 0", e);
        if (direction != null &&
                !(direction.equals("outbound") || direction.equals("inbound") || direction.equals("both"))) {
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
        out.writeOptionalString(createdBy);
    }
}
