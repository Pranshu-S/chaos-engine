package org.opensearch.chaos.plugin.trace;

import org.opensearch.action.ActionType;

public class FetchTracesAction extends ActionType<FetchTracesNodesResponse> {
    public static final String NAME = "cluster:admin/chaos/trace/fetch";
    public static final FetchTracesAction INSTANCE = new FetchTracesAction();
    private FetchTracesAction() { super(NAME, FetchTracesNodesResponse::new); }
}
