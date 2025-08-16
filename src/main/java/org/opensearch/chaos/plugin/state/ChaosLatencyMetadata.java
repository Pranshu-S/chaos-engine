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
 import java.util.EnumSet;

 public class ChaosLatencyMetadata implements Metadata.Custom, ToXContentFragment {
     public static final String NAME = "chaos_latency";

     private final long delayMs;
     private final long expiresAt;

     public ChaosLatencyMetadata(long delayMs, long expiresAt) {
         this.delayMs = delayMs;
         this.expiresAt = expiresAt;
     }

     public ChaosLatencyMetadata(StreamInput in) throws IOException {
         this.delayMs = in.readVLong();
         this.expiresAt = in.readZLong();
     }

     public long delayMs()   { return delayMs; }
     public long expiresAt() { return expiresAt; }

     @Override public String getWriteableName() { return NAME; }

     @Override
     public void writeTo(StreamOutput out) throws IOException {
         out.writeVLong(delayMs);
         out.writeZLong(expiresAt);
     }

     // IMPORTANT: return a NamedDiff, not a plain Diff
     @Override
     public Diff<Metadata.Custom> diff(Metadata.Custom previousState) {
         final ChaosLatencyMetadata self = this;
         return new NamedDiff<Metadata.Custom>() {
             @Override public String getWriteableName() { return NAME; }
             @Override public void writeTo(StreamOutput out) throws IOException { self.writeTo(out); }
             @Override public Metadata.Custom apply(Metadata.Custom part) { return self; }
         };
     }

     // Reader for the diff (OpenSearch uses this via the NamedWriteableRegistry)
     public static NamedDiff<Metadata.Custom> readDiffFrom(StreamInput in) throws IOException {
         final ChaosLatencyMetadata meta = new ChaosLatencyMetadata(in);
         return new NamedDiff<Metadata.Custom>() {
             @Override public String getWriteableName() { return NAME; }
             @Override public void writeTo(StreamOutput out) throws IOException { meta.writeTo(out); }
             @Override public Metadata.Custom apply(Metadata.Custom part) { return meta; }
         };
     }

     // Render fields only (no startObject/endObject)
     @Override
     public XContentBuilder toXContent(XContentBuilder b, Params params) throws IOException {
         b.field("delay_ms", delayMs);
         b.field("expires_at", expiresAt);
         return b;
     }

     @Override
     public EnumSet<Metadata.XContentContext> context() {
         return EnumSet.of(Metadata.XContentContext.API, Metadata.XContentContext.GATEWAY);
     }

     @Override
     public Version getMinimalSupportedVersion() {
         return Version.V_2_0_0; // or Version.CURRENT.minimumCompatibilityVersion()
     }

     // Null-safe helper
     public static ChaosLatencyMetadata get(org.opensearch.cluster.ClusterState state) {
         if (state == null) return null;
         final Metadata md = state.metadata();
         if (md == null) return null;
         return md.custom(NAME);
     }
 }
