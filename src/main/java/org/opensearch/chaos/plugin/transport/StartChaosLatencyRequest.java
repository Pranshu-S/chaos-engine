package org.opensearch.chaos.plugin.transport;

import org.opensearch.action.ActionRequestValidationException;
import org.opensearch.action.support.clustermanager.ClusterManagerNodeRequest;
import org.opensearch.action.support.master.MasterNodeRequest;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;

import java.io.IOException;

import static org.opensearch.action.ValidateActions.addValidationError;

public class StartChaosLatencyRequest extends ClusterManagerNodeRequest<StartChaosLatencyRequest> {

    private long delayMs;
    private long durationMs;

    public StartChaosLatencyRequest(long delayMs, long durationMs) {
        this.delayMs = delayMs;
        this.durationMs = durationMs;
    }

    public StartChaosLatencyRequest(StreamInput in) throws IOException {
        super(in);
        this.delayMs = in.readVLong();
        this.durationMs = in.readVLong();
    }

    public long getDelayMs() { return delayMs; }
    public long getDurationMs() { return durationMs; }

    @Override
    public ActionRequestValidationException validate() {
        ActionRequestValidationException e = null;
        if (delayMs < 0) {
            e = addValidationError("delay_ms must be >= 0", e);
        }
        if (durationMs <= 0) {
            e = addValidationError("duration_ms must be > 0", e);
        }
        return e;
    }

    @Override
    public void writeTo(StreamOutput out) throws IOException {
        super.writeTo(out);
        out.writeVLong(delayMs);
        out.writeVLong(durationMs);
    }
}
