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
import java.util.EnumSet;
import java.util.List;

import org.opensearch.Version;
import org.opensearch.cluster.Diff;
import org.opensearch.cluster.NamedDiff;
import org.opensearch.cluster.metadata.Metadata;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.xcontent.ToXContentFragment;
import org.opensearch.core.xcontent.XContentBuilder;

/**
 * {@code ChaosMetadata} is a custom {@link Metadata.Custom} implementation used to persist and
 * propagate chaos testing rules across the OpenSearch cluster state.
 *
 * <p>It encapsulates a list of {@link ChaosRule} objects that describe active chaos ChaosExperiment
 * (e.g., artificial latency, dropped requests, partitions). Because it is part of the cluster state
 * metadata, the rules are automatically distributed to all nodes and survive master failover,
 * ensuring consistent behavior across the cluster.
 *
 * <h2>Example XContent Output</h2>
 *
 * <pre>
 * {
 *   "rules": [
 *     { "experimentType": "latency", "delay_ms": 500, "expires_at": 1695400000000 },
 *     { "experimentType": "drop", "percentage": 10 }
 *   ]
 * }
 * </pre>
 *
 * <h2>Versioning</h2>
 *
 * The minimal supported version is {@link Version#V_2_0_0}, ensuring compatibility with OpenSearch
 * clusters starting from 2.0.
 */
public class ChaosMetadata implements Metadata.Custom, ToXContentFragment {
    public static final String NAME = "chaos_experiments";
    private final List<ChaosRule> rules;

    public ChaosMetadata(List<ChaosRule> rules) {
        this.rules = rules;
    }

    public List<ChaosRule> getRules() {
        return rules;
    }

    public ChaosMetadata(StreamInput in) throws IOException {
        int n = in.readVInt();
        this.rules = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            this.rules.add(new ChaosRule(in));
        }
    }

    @Override
    public void writeTo(StreamOutput out) throws IOException {
        out.writeVInt(rules.size());
        for (ChaosRule r : rules) r.writeTo(out);
    }

    @Override
    public String getWriteableName() {
        return NAME;
    }

    @Override
    public EnumSet<Metadata.XContentContext> context() {
        return EnumSet.of(Metadata.XContentContext.API, Metadata.XContentContext.GATEWAY);
    }

    @Override
    public Version getMinimalSupportedVersion() {
        return Version.V_2_0_0;
    }

    // todo: Modify this to send diff instead
    @Override
    public Diff<Metadata.Custom> diff(Metadata.Custom previousState) {
        final ChaosMetadata self = this;
        return new NamedDiff<>() {
            @Override
            public String getWriteableName() {
                return NAME;
            }

            @Override
            public void writeTo(StreamOutput out) throws IOException {
                self.writeTo(out);
            }

            @Override
            public Metadata.Custom apply(Metadata.Custom part) {
                return self;
            }
        };
    }

    // todo: Modify this to read diff instead
    public static NamedDiff<Metadata.Custom> readDiffFrom(StreamInput in) throws IOException {
        final ChaosMetadata m = new ChaosMetadata(in);
        return new NamedDiff<>() {
            @Override
            public String getWriteableName() {
                return NAME;
            }

            @Override
            public void writeTo(StreamOutput out) throws IOException {
                m.writeTo(out);
            }

            @Override
            public Metadata.Custom apply(Metadata.Custom part) {
                return m;
            }
        };
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder b, Params params) throws IOException {
        b.field("rules");
        b.startArray();
        for (var r : rules) {
            r.toXContent(b, params);
        }
        b.endArray();
        return b;
    }

    public ChaosMetadata removeRule(String ruleId) {
        List<ChaosRule> newRules =
                rules.stream()
                        .filter(rule -> !rule.getId().equals(ruleId))
                        .collect(java.util.stream.Collectors.toList());
        return new ChaosMetadata(newRules);
    }

    public static ChaosMetadata get(org.opensearch.cluster.ClusterState state) {
        if (state == null || state.metadata() == null) return null;
        return state.metadata().custom(NAME);
    }
}
