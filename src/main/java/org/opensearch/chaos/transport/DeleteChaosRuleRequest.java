/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.transport;

import java.io.IOException;

import org.opensearch.action.ActionRequestValidationException;
import org.opensearch.action.support.clustermanager.ClusterManagerNodeRequest;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.xcontent.ToXContentObject;
import org.opensearch.core.xcontent.XContentBuilder;

public class DeleteChaosRuleRequest extends ClusterManagerNodeRequest<DeleteChaosRuleRequest>
        implements ToXContentObject {

    private final String ruleId;

    public DeleteChaosRuleRequest(String ruleId) {
        this.ruleId = ruleId;
    }

    public DeleteChaosRuleRequest(StreamInput in) throws IOException {
        super(in);
        this.ruleId = in.readString();
    }

    @Override
    public void writeTo(StreamOutput out) throws IOException {
        super.writeTo(out);
        out.writeString(ruleId);
    }

    @Override
    public ActionRequestValidationException validate() {
        if (ruleId == null || ruleId.trim().isEmpty()) {
            ActionRequestValidationException validationException =
                    new ActionRequestValidationException();
            validationException.addValidationError("rule_id is required");
            return validationException;
        }
        return null;
    }

    public String getRuleId() {
        return ruleId;
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder builder, Params params) throws IOException {
        builder.startObject();
        builder.field("ruleId", ruleId);
        builder.endObject();
        return builder;
    }
}
