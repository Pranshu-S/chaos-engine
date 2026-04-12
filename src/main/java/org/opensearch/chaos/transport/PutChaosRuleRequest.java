/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.transport;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.opensearch.action.ActionRequestValidationException;
import org.opensearch.action.support.clustermanager.ClusterManagerNodeRequest;
import org.opensearch.chaos.state.ChaosExperiment;
import org.opensearch.chaos.state.ChaosScope;
import org.opensearch.chaos.state.InterceptLayer;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.xcontent.ToXContentObject;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.core.xcontent.XContentParser;
import org.opensearch.core.xcontent.XContentParserUtils;

/** Transport request to create a new {@link org.opensearch.chaos.state.ChaosRule}. */
public class PutChaosRuleRequest extends ClusterManagerNodeRequest<PutChaosRuleRequest>
        implements ToXContentObject {

    private final long createdTimestamp;
    private final long startTimestamp;
    private final long endTimestamp;
    private final ChaosExperiment experiment;
    private final List<ChaosScope> scopes;
    private final InterceptLayer target;

    public long getCreatedTimestamp() {
        return createdTimestamp;
    }

    public long getStartTimestamp() {
        return startTimestamp;
    }

    public long getEndTimestamp() {
        return endTimestamp;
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

    public PutChaosRuleRequest(
            long createdTimestamp,
            long startTimestamp,
            long endTimestamp,
            ChaosExperiment experiment,
            List<ChaosScope> scopes,
            InterceptLayer target) {
        this.createdTimestamp = createdTimestamp;
        this.startTimestamp = startTimestamp;
        this.endTimestamp = endTimestamp;
        this.experiment = Objects.requireNonNull(experiment, "[experiment] must not be null");
        this.scopes = List.copyOf(scopes);
        this.target = target;
    }

    public PutChaosRuleRequest(StreamInput in) throws IOException {
        super(in);
        this.createdTimestamp = in.readLong();
        this.startTimestamp = in.readLong();
        this.endTimestamp = in.readLong();
        this.experiment = ChaosExperiment.readFrom(in);

        int numScopes = in.readVInt();
        List<ChaosScope> tmp = new ArrayList<>(numScopes);
        for (int i = 0; i < numScopes; i++) {
            tmp.add(ChaosScope.readFrom(in));
        }
        this.scopes = List.copyOf(tmp);
        this.target = in.readEnum(InterceptLayer.class);
    }

    @Override
    public void writeTo(StreamOutput out) throws IOException {
        super.writeTo(out);
        out.writeLong(createdTimestamp);
        out.writeLong(startTimestamp);
        out.writeLong(endTimestamp);
        experiment.writeTo(out);
        out.writeVInt(scopes.size());
        for (ChaosScope s : scopes) {
            s.writeTo(out);
        }
        out.writeEnum(target);
    }

    @Override
    public ActionRequestValidationException validate() {
        return null;
    }

    public static PutChaosRuleRequest parse(XContentParser parser) throws IOException {
        long createdTs = System.currentTimeMillis();
        long startTs = createdTs;
        long endTs = -1L;
        long durationMs = -1L;

        ChaosExperiment experiment = null;
        List<ChaosScope> scopes = new ArrayList<>();

        InterceptLayer target = null;

        XContentParserUtils.ensureExpectedToken(
                XContentParser.Token.START_OBJECT, parser.currentToken(), parser);

        while (parser.nextToken() != XContentParser.Token.END_OBJECT) {
            String fieldName = parser.currentName();
            parser.nextToken();
            switch (fieldName) {
                case "start_timestamp" -> startTs = parser.longValue();
                case "end_timestamp" -> endTs = parser.longValue();
                case "duration_ms" -> durationMs = parser.longValue();
                case "experiment" -> {
                    XContentParserUtils.ensureExpectedToken(
                            XContentParser.Token.START_OBJECT, parser.currentToken(), parser);
                    experiment = ChaosExperiment.parse(parser);
                }
                case "scopes" -> {
                    XContentParserUtils.ensureExpectedToken(
                            XContentParser.Token.START_ARRAY, parser.currentToken(), parser);
                    while (parser.nextToken() != XContentParser.Token.END_ARRAY) {
                        scopes.add(ChaosScope.parse(parser));
                    }
                }
                case "target" -> {
                    target = InterceptLayer.valueOf(parser.text().toUpperCase(Locale.ROOT));
                }
                default -> parser.skipChildren();
            }
        }

        if (target == null) {
            throw new IllegalArgumentException("[target] must be provided");
        }

        if (experiment == null) {
            throw new IllegalArgumentException("[experiment] must be provided");
        }
        if (scopes.isEmpty()) {
            throw new IllegalArgumentException("[scopes] must be provided");
        }

        if (Objects.equals(endTs, -1L)) {
            if (!Objects.equals(durationMs, -1L)) {
                endTs = startTs + durationMs;
            } else {
                throw new IllegalArgumentException(
                        "Either [duration_ms] or [end_timestamp] must be provided");
            }
        }
        return new PutChaosRuleRequest(createdTs, startTs, endTs, experiment, scopes, target);
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder builder, Params params) throws IOException {
        builder.startObject();
        builder.field("created_timestamp", createdTimestamp);
        builder.field("start_timestamp", startTimestamp);
        builder.field("end_timestamp", endTimestamp);
        builder.field("experiment");
        experiment.toXContent(builder, params);
        builder.startArray("scopes");
        for (ChaosScope scope : scopes) {
            scope.toXContent(builder, params);
        }
        builder.endArray();
        builder.field("target", target);
        builder.endObject();
        return builder;
    }
}
