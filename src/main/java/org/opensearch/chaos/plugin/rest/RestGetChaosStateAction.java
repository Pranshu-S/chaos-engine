package org.opensearch.chaos.plugin.rest;

import org.opensearch.core.action.ActionListener;
import org.opensearch.action.admin.cluster.state.ClusterStateAction;
import org.opensearch.action.admin.cluster.state.ClusterStateRequest;
import org.opensearch.action.admin.cluster.state.ClusterStateResponse;
import org.opensearch.client.node.NodeClient;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.rest.BaseRestHandler;
import org.opensearch.rest.BytesRestResponse;
import org.opensearch.rest.RestChannel;
import org.opensearch.rest.RestRequest;

import java.io.IOException;
import java.util.List;

import static org.opensearch.rest.RestRequest.Method.GET;
import org.opensearch.core.rest.RestStatus;

import org.opensearch.chaos.plugin.state.ChaosLatencyMetadata;

public class RestGetChaosStateAction extends BaseRestHandler {

    @Override
    public String getName() { return "chaos_get_state"; }

    @Override
    public List<Route> routes() {
        return List.of(new Route(GET, "/_chaos/state"));
    }

    @Override
    protected RestChannelConsumer prepareRequest(RestRequest request, NodeClient client) throws IOException {
        ClusterStateRequest csr = new ClusterStateRequest();
        csr.clear().metadata(true);
        return (RestChannel channel) -> client.execute(ClusterStateAction.INSTANCE, csr,
                new ActionListener<ClusterStateResponse>() {
                    @Override
                    public void onResponse(ClusterStateResponse resp) {
                        try {
                            XContentBuilder b = channel.newBuilder();
                            b.startObject();
                            ChaosLatencyMetadata meta = resp.getState().metadata().custom(ChaosLatencyMetadata.NAME);
                            b.startObject("chaos_latency");
                            if (meta != null) {
                                long now = System.currentTimeMillis();
                                b.field("delay_ms", meta.delayMs());
                                b.field("expires_at", meta.expiresAt());
                            } else {
                                b.field("active", false);
                            }
                            b.endObject();
                            b.endObject();
                            channel.sendResponse(new BytesRestResponse(RestStatus.OK, b));
                        } catch (IOException e) {
                            try {
                                channel.sendResponse(new BytesRestResponse(channel, e));
                            } catch (IOException ex) {
                                throw new RuntimeException(ex);
                            }
                        }
                    }
                    @Override
                    public void onFailure(Exception e) {
                        try {
                            channel.sendResponse(new BytesRestResponse(channel, e));
                        } catch (IOException ex) {
                            throw new RuntimeException(ex);
                        }
                    }
                });
    }
}
