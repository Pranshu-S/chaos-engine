/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.trace;

import java.io.IOException;

import org.opensearch.core.xcontent.ToXContentObject;
import org.opensearch.core.xcontent.XContentBuilder;

public class TraceSpan implements ToXContentObject {

    public final long startMs;
    public final long durationMs;
    public final String action;
    public final String srcNodeId;
    public final String srcNodeName;
    public final String dstNodeId;
    public final String dstNodeName;
    public final boolean success;
    public final String error;

    public TraceSpan(
            long startMs,
            long durationMs,
            String action,
            String srcNodeId,
            String srcNodeName,
            String dstNodeId,
            String dstNodeName,
            boolean success,
            String error) {
        this.startMs = startMs;
        this.durationMs = durationMs;
        this.action = action;
        this.srcNodeId = srcNodeId;
        this.srcNodeName = srcNodeName;
        this.dstNodeId = dstNodeId;
        this.dstNodeName = dstNodeName;
        this.success = success;
        this.error = error;
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder builder, Params params) throws IOException {
        builder.startObject();
        builder.field("start_ms", startMs);
        builder.field("duration_ms", durationMs);
        builder.field("action", action);
        builder.field("src_node_id", srcNodeId);
        builder.field("src_node_name", srcNodeName);
        builder.field("dst_node_id", dstNodeId);
        builder.field("dst_node_name", dstNodeName);
        builder.field("success", success);
        if (error != null) {
            builder.field("error", error);
        }
        builder.endObject();
        return builder;
    }
}
