package org.opensearch.chaos.plugin.transport;

import org.opensearch.action.ActionType;

public class ForceStopRulesAction extends ActionType<ForceStopRulesResponse> {
    public static final String NAME = "cluster:admin/chaos/force_stop";
    public static final ForceStopRulesAction INSTANCE = new ForceStopRulesAction();
    private ForceStopRulesAction() {
        super(NAME, ForceStopRulesResponse::new);
    }
}
