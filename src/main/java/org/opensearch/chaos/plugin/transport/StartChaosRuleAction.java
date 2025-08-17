package org.opensearch.chaos.plugin.transport;

import org.opensearch.action.ActionType;

public class StartChaosRuleAction extends ActionType<StartChaosRuleResponse> {
    public static final String NAME = "cluster:admin/chaos/rules/start";
    public static final StartChaosRuleAction INSTANCE = new StartChaosRuleAction();

    private StartChaosRuleAction() {
        super(NAME, StartChaosRuleResponse::new);
    }
}
