/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.state;

import java.io.IOException;
import java.util.Objects;
import java.util.UUID;

import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.common.io.stream.Writeable;
import org.opensearch.core.xcontent.ToXContentObject;
import org.opensearch.core.xcontent.XContentBuilder;

public class TraceRequest implements Writeable, ToXContentObject {

    private final String requestId;
    private final String requestName;
    private final long durationMs;
    private final long startTime;
    private final long endTime;
    private final long expiryTime;

    public TraceRequest(String requestName, long durationMs) {
        this.requestId = UUID.randomUUID().toString();
        this.requestName = requestName;
        this.durationMs = durationMs;
        this.startTime = System.currentTimeMillis();
        this.endTime = startTime + durationMs;
        this.expiryTime = endTime + (5 * 60 * 1000); // 5 minutes after end
    }

    public TraceRequest(StreamInput in) throws IOException {
        this.requestId = in.readString();
        this.requestName = in.readString();
        this.durationMs = in.readLong();
        this.startTime = in.readLong();
        this.endTime = in.readLong();
        this.expiryTime = in.readLong();
    }

    @Override
    public void writeTo(StreamOutput out) throws IOException {
        out.writeString(requestId);
        out.writeString(requestName);
        out.writeLong(durationMs);
        out.writeLong(startTime);
        out.writeLong(endTime);
        out.writeLong(expiryTime);
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder builder, Params params) throws IOException {
        builder.startObject();
        builder.field("request_id", requestId);
        builder.field("request_name", requestName);
        builder.field("duration_ms", durationMs);
        builder.field("start_time", startTime);
        builder.field("end_time", endTime);
        builder.field("expiry_time", expiryTime);
        builder.endObject();
        return builder;
    }

    public String getRequestId() {
        return requestId;
    }

    public String getRequestName() {
        return requestName;
    }

    public long getDurationMs() {
        return durationMs;
    }

    public long getStartTime() {
        return startTime;
    }

    public long getEndTime() {
        return endTime;
    }

    public long getExpiryTime() {
        return expiryTime;
    }

    public boolean isActive() {
        long now = System.currentTimeMillis();
        return now >= startTime && now <= endTime;
    }

    public boolean isExpired() {
        return System.currentTimeMillis() > expiryTime;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        TraceRequest that = (TraceRequest) o;
        return Objects.equals(requestId, that.requestId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(requestId);
    }
}
