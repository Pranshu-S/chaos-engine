package org.opensearch.chaos.plugin.transport;

import org.opensearch.action.ActionType;

public class StartChaosLatencyAction extends ActionType<StartChaosLatencyResponse> {
    public static final String NAME = "cluster:admin/chaos/latency/start";
    public static final StartChaosLatencyAction INSTANCE = new StartChaosLatencyAction();

    private StartChaosLatencyAction() {
        super(NAME, StartChaosLatencyResponse::new);
    }
}
