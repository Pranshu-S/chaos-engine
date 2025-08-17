package org.opensearch.chaos.plugin.state;

import org.opensearch.Version;
import org.opensearch.cluster.Diff;
import org.opensearch.cluster.NamedDiff;
import org.opensearch.cluster.metadata.Metadata;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.xcontent.ToXContentFragment;
import org.opensearch.core.xcontent.XContentBuilder;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

public class ChaosMetadata implements Metadata.Custom, ToXContentFragment {
    public static final String NAME = "chaos_rules";

    private final List<ChaosRule> rules;

    public ChaosMetadata(List<ChaosRule> rules) { this.rules = List.copyOf(rules); }
    public List<ChaosRule> rules() { return rules; }

    public ChaosMetadata(StreamInput in) throws IOException {
        int n = in.readVInt();
        List<ChaosRule> tmp = new ArrayList<>(n);
        for (int i=0;i<n;i++) tmp.add(new ChaosRule(in));
        this.rules = List.copyOf(tmp);
    }

    @Override public String getWriteableName() { return NAME; }

    @Override public void writeTo(StreamOutput out) throws IOException {
        out.writeVInt(rules.size());
        for (ChaosRule r : rules) r.writeTo(out);
    }

    @Override
    public Diff<Metadata.Custom> diff(Metadata.Custom previousState) {
        final ChaosMetadata self = this;
        return new NamedDiff<>() {
            @Override public String getWriteableName() { return NAME; }
            @Override public void writeTo(StreamOutput out) throws IOException { self.writeTo(out); }
            @Override public Metadata.Custom apply(Metadata.Custom part) { return self; } // full replace
        };
    }

    public static NamedDiff<Metadata.Custom> readDiffFrom(StreamInput in) throws IOException {
        final ChaosMetadata m = new ChaosMetadata(in);
        return new NamedDiff<>() {
            @Override public String getWriteableName() { return NAME; }
            @Override public void writeTo(StreamOutput out) throws IOException { m.writeTo(out); }
            @Override public Metadata.Custom apply(Metadata.Custom part) { return m; }
        };
    }

    @Override public EnumSet<Metadata.XContentContext> context() {
        return EnumSet.of(Metadata.XContentContext.API, Metadata.XContentContext.GATEWAY);
    }

    @Override public Version getMinimalSupportedVersion() { return Version.V_2_0_0; }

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

    public static ChaosMetadata get(org.opensearch.cluster.ClusterState state) {
        if (state == null || state.metadata() == null) return null;
        return state.metadata().custom(NAME);
    }
}
