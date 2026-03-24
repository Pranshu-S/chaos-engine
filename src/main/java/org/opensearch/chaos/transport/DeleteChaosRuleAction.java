/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.transport;

import org.opensearch.action.ActionType;

public class DeleteChaosRuleAction extends ActionType<DeleteChaosRuleResponse> {

    public static final DeleteChaosRuleAction INSTANCE = new DeleteChaosRuleAction();
    public static final String NAME = "cluster:admin/chaos/rule/delete";

    private DeleteChaosRuleAction() {
        super(NAME, DeleteChaosRuleResponse::new);
    }
}
