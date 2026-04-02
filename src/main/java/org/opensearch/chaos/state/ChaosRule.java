/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.state;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.opensearch.chaos.transport.PutChaosRuleRequest;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.common.io.stream.Writeable;
import org.opensearch.core.xcontent.ToXContentFragment;
import org.opensearch.core.xcontent.XContentBuilder;

/**
 * {@code ChaosRule} defines a single chaos experiment rule. Rules are persisted in cluster state
 * and distributed across nodes.
 */
public class ChaosRule implements Writeable, ToXContentFragment {

    private final String id;
    private final long createdTimestamp;
    private final long startTimestamp;
    private final long endTimestamp;
    private final ChaosExperiment experiment;
    private final List<ChaosScope> scopes;

    private final InterceptLayer target;

    public String getId() {
        return id;
    }

    public long getStartTimestamp() {
        return startTimestamp;
    }

    public long getEndTimestamp() {
        return endTimestamp;
    }

    public List<ChaosScope> getActiveScopes() {
        if (!isActive()) {
            return List.of();
        }
        return scopes;
    }

    public boolean isActive() {
        long now = System.currentTimeMillis();
        return now >= startTimestamp && now <= endTimestamp;
    }

    public ChaosExperiment getExperiment() {
        return experiment;
    }

    public List<ChaosScope> getScopes() {
        return scopes;
    }

    public InterceptLayer getTarget() {
        return target;
    }

    public ChaosRule(
            String id,
            long createdTimestamp,
            long startTimestamp,
            long endTimestamp,
            ChaosExperiment experiment,
            List<ChaosScope> scopes,
            InterceptLayer target) {
        this.id = id;
        this.createdTimestamp = createdTimestamp;
        this.startTimestamp = startTimestamp;
        this.endTimestamp = endTimestamp;
        this.experiment = experiment;
        this.scopes = scopes;
        this.target = target;
    }

    public ChaosRule(StreamInput in) throws IOException {
        this.id = in.readString();
        this.createdTimestamp = in.readLong();
        this.startTimestamp = in.readLong();
        this.endTimestamp = in.readLong();
        this.experiment = ChaosExperiment.readFrom(in);
        int numScopes = in.readVInt();

        this.scopes = new ArrayList<>(numScopes);
        for (int i = 0; i < numScopes; i++) {
            scopes.add(ChaosScope.readFrom(in));
        }
        this.target = in.readEnum(InterceptLayer.class);
    }

    @Override
    public void writeTo(StreamOutput out) throws IOException {
        out.writeString(id);
        out.writeLong(createdTimestamp);
        out.writeLong(startTimestamp);
        out.writeLong(endTimestamp);
        experiment.writeTo(out);
        out.writeVInt(scopes.size());
        for (ChaosScope scope : scopes) {
            scope.writeTo(out);
        }
        out.writeEnum(target);
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder b, Params p) throws IOException {
        b.startObject();
        b.field("id", id);
        b.field("created_timestamp", createdTimestamp);
        b.field("start_timestamp", startTimestamp);
        b.field("end_timestamp", endTimestamp);
        b.startObject("experiment");
        experiment.toXContent(b, p);
        b.endObject();

        b.startArray("scopes");
        for (ChaosScope scope : scopes) {
            scope.toXContent(b, p);
        }
        b.endArray();
        b.field("target", target);
        b.endObject();
        return b;
    }

    public static ChaosRule fromRequest(PutChaosRuleRequest request) {
        String id = UUID.randomUUID().toString();

        return new ChaosRule(
                id,
                request.getCreatedTimestamp(),
                request.getStartTimestamp(),
                request.getEndTimestamp(),
                request.getExperiment(),
                request.getScopes(),
                request.getTarget());
    }
}
