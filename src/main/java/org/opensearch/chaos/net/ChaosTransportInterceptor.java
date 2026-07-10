/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.net;

import java.util.Objects;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.opensearch.action.IndicesRequest;
import org.opensearch.chaos.scope.IndexScope;
import org.opensearch.chaos.service.ChaosService;
import org.opensearch.chaos.state.InterceptLayer;
import org.opensearch.core.transport.TransportResponse;
import org.opensearch.threadpool.ThreadPool;
import org.opensearch.transport.Transport;
import org.opensearch.transport.TransportInterceptor;
import org.opensearch.transport.TransportRequest;
import org.opensearch.transport.TransportRequestOptions;
import org.opensearch.transport.TransportResponseHandler;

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
                    Runnable proceed =
                            () -> sender.sendRequest(connection, action, request, options, handler);

                    for (var rule : chaosService.getActiveRulesForLayer(InterceptLayer.TRANSPORT)) {
                        var scopes = rule.getActiveScopes();
                        if (scopes != null
                                && !scopes.isEmpty()
                                && scopes.stream()
                                        .allMatch(
                                                s -> {
                                                    if (s instanceof IndexScope) {
                                                        return matchesIndexScope(
                                                                (IndexScope) s, request);
                                                    }
                                                    return s.matches(action, connection.getNode());
                                                })) {
                            proceed =
                                    rule.getExperiment()
                                            .apply(
                                                    proceed,
                                                    action,
                                                    connection,
                                                    request,
                                                    options,
                                                    handler,
                                                    threadPool);
                            break;
                        }
                    }

                    proceed.run();

                } catch (Exception e) {
                    handler.handleException(
                            new org.opensearch.transport.TransportException("CHAOS: error", e));
                }
            }
        };
    }

    private static boolean matchesIndexScope(IndexScope scope, TransportRequest request) {
        if (!(request instanceof IndicesRequest)) {
            return false;
        }
        String[] indices = ((IndicesRequest) request).indices();
        if (indices == null || indices.length == 0) {
            return false;
        }
        for (String index : indices) {
            if (scope.matchesIndex(index)) {
                return true;
            }
        }
        return false;
    }
}
