/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.net;

import java.io.IOException;

import org.opensearch.chaos.service.TraceService;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.transport.TransportResponse;
import org.opensearch.transport.*;

public class TraceTransportInterceptor implements TransportInterceptor {

    private final TraceService traceService;

    public TraceTransportInterceptor(TraceService traceService) {
        this.traceService = traceService;
    }

    @Override
    public AsyncSender interceptSender(AsyncSender sender) {
        return new AsyncSender() {
            @Override
            public <T extends TransportResponse> void sendRequest(
                    Transport.Connection conn,
                    String action,
                    TransportRequest request,
                    TransportRequestOptions options,
                    TransportResponseHandler<T> handler) {

                // Skip if no active traces
                if (!traceService.hasActiveTrace()) {
                    sender.sendRequest(conn, action, request, options, handler);
                    return;
                }

                final long startMs = System.currentTimeMillis();

                TransportResponseHandler<T> wrapped =
                        new TransportResponseHandler<T>() {
                            @Override
                            public T read(StreamInput in) throws IOException {
                                return handler.read(in);
                            }

                            @Override
                            public void handleResponse(T response) {
                                long durationMs = System.currentTimeMillis() - startMs;
                                traceService.recordTrace(
                                        action, conn.getNode(), startMs, durationMs, true, null);
                                handler.handleResponse(response);
                            }

                            @Override
                            public void handleException(TransportException e) {
                                long durationMs = System.currentTimeMillis() - startMs;
                                traceService.recordTrace(
                                        action,
                                        conn.getNode(),
                                        startMs,
                                        durationMs,
                                        false,
                                        e.getClass().getSimpleName());
                                handler.handleException(e);
                            }

                            @Override
                            public String executor() {
                                return handler.executor();
                            }
                        };

                sender.sendRequest(conn, action, request, options, wrapped);
            }
        };
    }
}
