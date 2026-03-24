/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.transport;

import org.opensearch.action.ActionType;

public class PutChaosRuleAction extends ActionType<PutChaosRuleResponse> {
    public static final String NAME = "cluster:admin/chaos/rules";
    public static final PutChaosRuleAction INSTANCE = new PutChaosRuleAction();

    private PutChaosRuleAction() {
        super(NAME, PutChaosRuleResponse::new);
    }
}
