/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.transport;

import java.io.IOException;

import org.opensearch.core.action.ActionResponse;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.xcontent.ToXContentObject;
import org.opensearch.core.xcontent.XContentBuilder;

public class DeleteChaosRuleResponse extends ActionResponse implements ToXContentObject {

    private final boolean acknowledged;
    private final String ruleId;

    public DeleteChaosRuleResponse(boolean acknowledged, String ruleId) {
        this.acknowledged = acknowledged;
        this.ruleId = ruleId;
    }

    public DeleteChaosRuleResponse(StreamInput in) throws IOException {
        super(in);
        this.acknowledged = in.readBoolean();
        this.ruleId = in.readString();
    }

    @Override
    public void writeTo(StreamOutput out) throws IOException {
        out.writeBoolean(acknowledged);
        out.writeString(ruleId);
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder builder, Params params) throws IOException {
        builder.startObject();
        builder.field("acknowledged", acknowledged);
        builder.field("rule_id", ruleId);
        builder.endObject();
        return builder;
    }

    public boolean isAcknowledged() {
        return acknowledged;
    }
}
