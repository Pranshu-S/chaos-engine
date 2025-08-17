package org.opensearch.chaos.plugin.net;

import org.opensearch.transport.TransportInterceptor;
import org.opensearch.transport.TransportRequest;
import org.opensearch.transport.TransportRequestOptions;
import org.opensearch.core.transport.TransportResponse;
import org.opensearch.transport.TransportResponseHandler;
import org.opensearch.transport.Transport;
import org.opensearch.threadpool.ThreadPool;
import org.opensearch.chaos.plugin.ChaosService;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.Objects;

public class LatencyTransportInterceptor implements TransportInterceptor {
    private static final Logger log = LogManager.getLogger(LatencyTransportInterceptor.class);

    private final ChaosService chaos;
    private final ThreadPool threadPool;

    public LatencyTransportInterceptor(ChaosService chaos, ThreadPool threadPool) {
        this.chaos = Objects.requireNonNull(chaos);
        this.threadPool = Objects.requireNonNull(threadPool);
    }

    @Override
    public AsyncSender interceptSender(AsyncSender sender) {
        return new AsyncSender() {
            @Override
            public <T extends TransportResponse> void sendRequest(
                    Transport.Connection connection, String action, TransportRequest request,
                    TransportRequestOptions options, TransportResponseHandler<T> handler) {
                ChaosService.Decision d = chaos.decide(action, connection.getNode(), System.currentTimeMillis());
                if (d.block) {
                    handler.handleException(new org.opensearch.transport.TransportException("CHAOS: blocked by rule"));
                    return;
                }
                if (d.drop) {
                    // Best-effort: convert to error to avoid hanging callers (drop would hang)
                    handler.handleException(new org.opensearch.transport.TransportException("CHAOS: dropped by rule"));
                    return;
                }
                long delay = d.latencyMs;
                if (log.isTraceEnabled()) {
                    log.debug("CHAOS check action={} target={} delay={}", action, connection.getNode().getName(), delay);
                }
                if (delay <= 0) {
                    sender.sendRequest(connection, action, request, options, handler);
                    return;
                }
                if (log.isDebugEnabled()) {
                    log.debug("CHAOS delaying {} ms for action={} to {}",
                            delay, action, connection.getNode().getName());
                }
                threadPool.schedule(
                        () -> sender.sendRequest(connection, action, request, options, handler),
                        org.opensearch.common.unit.TimeValue.timeValueMillis(delay),
                        org.opensearch.threadpool.ThreadPool.Names.GENERIC
                );
            }
        };
    }
}
