package org.opensearch.chaos.plugin.net;

import org.opensearch.transport.Transport;
import org.opensearch.transport.TransportException;
import org.opensearch.transport.TransportInterceptor;
import org.opensearch.transport.TransportRequest;
import org.opensearch.transport.TransportRequestOptions;
import org.opensearch.transport.TransportResponseHandler;
import org.opensearch.threadpool.ThreadPool;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.chaos.plugin.trace.TracingService;
import org.opensearch.core.transport.TransportResponse;

import java.io.IOException;

public class TracingTransportInterceptor implements TransportInterceptor {
    private final ThreadPool threadPool;
    private final TracingService tracing;

    public TracingTransportInterceptor(ThreadPool threadPool, TracingService tracing) {
        this.threadPool = threadPool;
        this.tracing = tracing;
    }

    @Override
    public TransportInterceptor.AsyncSender interceptSender(TransportInterceptor.AsyncSender sender) {
        return new AsyncSender() {
            @Override
            public <T extends TransportResponse> void sendRequest(
                    Transport.Connection conn,
                    String action,
                    TransportRequest request,
                    TransportRequestOptions options,
                    TransportResponseHandler<T> handler) {

                final long startMs = System.currentTimeMillis();

                TransportResponseHandler<T> wrapped = new TransportResponseHandler<>() {
                    @Override
                    public T read(StreamInput in) throws IOException {
                        return handler.read(in);
                    }
                    @Override
                    public void handleResponse(T response) {
                        long dur = System.currentTimeMillis() - startMs;
                        tracing.addOutboundSpan(action, conn.getNode(), startMs, dur, true, null);
                        handler.handleResponse(response);
                    }
                    @Override
                    public void handleException(TransportException e) {
                        long dur = System.currentTimeMillis() - startMs;
                        tracing.addOutboundSpan(action, conn.getNode(), startMs, dur, false, e.getClass().getSimpleName());
                        handler.handleException(e);
                    }
                    @Override
                    public String executor() { return handler.executor(); }
                };

                sender.sendRequest(conn, action, request, options, wrapped);
            }
        };
    }
}
