package org.opensearch.chaos.plugin;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.opensearch.common.unit.TimeValue;
import org.opensearch.threadpool.ThreadPool;
import org.opensearch.transport.Transport;
import org.opensearch.transport.TransportInterceptor;
import org.opensearch.transport.TransportRequest;
import org.opensearch.transport.TransportRequestOptions;
import org.opensearch.transport.TransportResponseHandler;

public class LatencyTransportInterceptor implements TransportInterceptor {
    private static final Logger log = LogManager.getLogger(LatencyTransportInterceptor.class);

    private final long delayMillis;
    private final ThreadPool threadPool;

    public LatencyTransportInterceptor(long delayMillis, ThreadPool threadPool) {
        this.delayMillis = delayMillis;
        this.threadPool = threadPool;
    }

    @Override
    public AsyncSender interceptSender(AsyncSender sender) {
        return new AsyncSender() {
            @Override
            public <T extends org.opensearch.core.transport.TransportResponse> void sendRequest(
                    Transport.Connection connection,
                    String action,
                    TransportRequest request,
                    TransportRequestOptions options,
                    TransportResponseHandler<T> handler) {

                if (threadPool != null) {
                    if (log.isDebugEnabled()) {
                        log.debug("Delaying [{}] to [{}] by {} ms", action, connection.getNode().getName(), delayMillis);
                    }
                    threadPool.schedule(
                            () -> sender.sendRequest(connection, action, request, options, handler),
                            TimeValue.timeValueMillis(delayMillis),
                            ThreadPool.Names.GENERIC
                    );
                } else {
                    try { Thread.sleep(delayMillis); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
                    sender.sendRequest(connection, action, request, options, handler);
                }
            }
        };
    }
}
