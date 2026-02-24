package org.opensearch.chaos.rest;

import org.opensearch.core.rest.RestStatus;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.rest.BaseRestHandler;
import org.opensearch.rest.BytesRestResponse;
import org.opensearch.rest.RestRequest;
import org.opensearch.transport.client.node.NodeClient;

import java.io.IOException;
import java.util.List;

public class RestListExperimentsAction extends BaseRestHandler {

    @Override
    public String getName() {return "chaos_list_experiments";}

    @Override
    public List<Route> routes() {
        return List.of(
                new Route(RestRequest.Method.GET, "/_chaos/experiments")
        );
    }

    public void addParam(XContentBuilder b, String name, String type, boolean required, String desc) throws IOException {
        b.startObject(name);
        b.field("type", type);
        b.field("required", required);
        b.field("description", desc);
        b.endObject();
    }

    @Override
    protected RestChannelConsumer prepareRequest(RestRequest restRequest, NodeClient nodeClient) throws IOException {

        return channel -> {
            XContentBuilder builder = channel.newBuilder();
            builder.startObject();
            builder.startArray("experiments");

            builder.startObject();
            builder.field("type", "latency");
            builder.field("description", "Introduces artificial delay into operations");
            builder.array("targets", "transport", "blob");

            builder.startObject("parameters");

            addParam(builder, "delayMs", "long", true, "Base delay in milliseconds");
            addParam(builder, "jitterMs", "long", false, "Random jitter added to delay");
            addParam(builder, "sample", "double", false, "Skips random requests with sampling rate 0.0 - 1.0");

            builder.endObject();
            builder.endObject();

            builder.endArray();
            builder.endObject();
            channel.sendResponse(new BytesRestResponse(RestStatus.OK, builder));
        };
    }
}
