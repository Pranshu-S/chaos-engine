package org.opensearch.chaos.transport;

import org.opensearch.action.ActionType;

public class PutChaosRuleAction extends ActionType<PutChaosRuleResponse> {
    public static final String NAME = "cluster:admin/chaos/rules";
    public static final PutChaosRuleAction INSTANCE = new PutChaosRuleAction();

    private PutChaosRuleAction() {
        super(NAME, PutChaosRuleResponse::new);
    }
}
