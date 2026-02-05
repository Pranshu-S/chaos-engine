package org.opensearch.chaos.net;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.opensearch.chaos.service.ChaosService;
import org.opensearch.core.transport.TransportResponse;
import org.opensearch.threadpool.ThreadPool;
import org.opensearch.transport.Transport;
import org.opensearch.transport.TransportInterceptor;
import org.opensearch.transport.TransportRequest;
import org.opensearch.transport.TransportResponseHandler;
import org.opensearch.transport.TransportRequestOptions;

import java.util.Objects;

public class ChaosTransportInterceptor implements TransportInterceptor {

    private static final Logger log = LogManager.getLogger(ChaosTransportInterceptor.class);
    private final ChaosService chaosService;
    private final ThreadPool threadPool;

    public ChaosTransportInterceptor(ChaosService chaosService, ThreadPool threadPool) {
        this.chaosService = Objects.requireNonNull(chaosService);
        this.threadPool = Objects.requireNonNull(threadPool);
    }

    @Override
    public AsyncSender interceptSender(AsyncSender sender) {
        return new AsyncSender() {
            @Override
            public <T extends TransportResponse> void sendRequest(
                    Transport.Connection connection,
                    String action,
                    TransportRequest request,
                    TransportRequestOptions options,
                    TransportResponseHandler<T> handler) {

                try {
                    Runnable proceed = () -> sender.sendRequest(connection, action, request, options, handler);
                    
//                    for (var rule : chaosService.getActiveRules()) {
//                        var scopes = rule.getActiveScopes();
//                        if (scopes != null && !scopes.isEmpty() &&
//                                scopes.stream().allMatch(s -> s.matches(action, connection.getNode()))) {
//                            proceed = rule.getExperiment().apply(proceed, action, connection, request, options, handler, threadPool);
//                            break;
//                        }
//                    }

                    for (var rule : chaosService.getActiveRules()) {
                        log.info("Checking rule {} for action {}, isActive={}, startTime={}, currentTime={}",
                                rule.getId(), action, rule.isActive(), rule.getStartTimestamp(), System.currentTimeMillis());

                        if (!rule.isActive()) {
                            continue;
                        }
                        var scopes = rule.getScopes();
                        log.info("Rule {} is active, checking scopes for action {}", rule.getId(), action);

                        if (scopes != null && !scopes.isEmpty() &&
                                scopes.stream().allMatch(s -> s.matches(action, connection.getNode()))) {
                            log.info("Applying chaos experiment for action {}", action);
                            proceed = rule.getExperiment().apply(proceed, action, connection, request, options, handler, threadPool);
                            break;
                        } else {
                            log.info("Scopes did not match for action {}", action);
                        }
                    }


                    proceed.run();

                } catch (Exception e) {
                    handler.handleException(new org.opensearch.transport.TransportException("CHAOS: error", e));
                }
            }
        };
    }
}

