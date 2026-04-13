/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.blob;

import java.io.InputStream;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.opensearch.chaos.service.ChaosService;
import org.opensearch.chaos.state.InterceptLayer;
import org.opensearch.common.blobstore.BlobContainerInterceptor;
import org.opensearch.common.blobstore.BlobMetadata;
import org.opensearch.threadpool.ThreadPool;

/**
 * Intercepts blob store operations (read, write, delete) and applies matching chaos experiments.
 *
 * <p>For each operation, this interceptor iterates over active chaos rules, checks whether the
 * rule targets the blob layer and whether its {@link BlobScope} matches the blob name and
 * operation type, and delegates to ChaosExperiment.applyToBlob() when a match is found.
 */
public class ChaosBlobInterceptor implements BlobContainerInterceptor {
    private static final Logger logger = LogManager.getLogger(ChaosBlobInterceptor.class);
    private final ChaosService chaosService;
    private final ThreadPool threadPool;

    public ChaosBlobInterceptor(ChaosService chaosService, ThreadPool threadPool) {
        this.chaosService = chaosService;
        this.threadPool = threadPool;
    }

    /**
     * Intercepts a blob read operation. Applies matching chaos experiments before returning
     * the original stream.
     */
    @Override
    public InputStream interceptReadBlob(String blobName, InputStream originalStream)
            throws Exception {
        for (var rule : chaosService.getActiveRules()) {
            if (!rule.isActive()) continue;

            InterceptLayer target = rule.getTarget();
            if (target == InterceptLayer.TRANSPORT) continue;

            boolean blobScopeMatch =
                    rule.getScopes().stream()
                            .filter(s -> s instanceof BlobScope)
                            .allMatch(
                                    s ->
                                            ((BlobScope) s).blobFilter(blobName)
                                                    && ((BlobScope) s).matchesOperation("read"));
            if (!blobScopeMatch) continue;

            try {
                rule.getExperiment().applyToBlob(blobName, threadPool);
            } catch (Exception e) {
                logger.error("Chaos blob injection failed for: {}", blobName, e);
                throw e;
            }
        }
        return originalStream;
    }

    /**
     * Intercepts a blob write operation. Applies matching chaos experiments before the
     * write proceeds. Wraps checked exceptions in {@link RuntimeException}.
     */
    @Override
    public void interceptWriteBlob(
            String blobName,
            InputStream originalStream,
            long blobSize,
            boolean failIfAlreadyExists) {
        for (var rule : chaosService.getActiveRules()) {
            if (!rule.isActive()) continue;

            InterceptLayer target = rule.getTarget();
            if (target == InterceptLayer.TRANSPORT) continue;

            boolean blobScopeMatch =
                    rule.getScopes().stream()
                            .filter(s -> s instanceof BlobScope)
                            .allMatch(
                                    s ->
                                            ((BlobScope) s).blobFilter(blobName)
                                                    && ((BlobScope) s).matchesOperation("write"));
            if (!blobScopeMatch) continue;

            try {
                rule.getExperiment().applyToBlob(blobName, threadPool);
            } catch (Exception e) {
                logger.error("Chaos blob injection failed for: {}", blobName, e);
                throw new RuntimeException(e);
            }
        }
    }

    /** Intercepts a blob delete operation. Applies matching chaos experiments before deletion. */
    @Override
    public void interceptDeleteBlob(String blobName) throws Exception {
        for (var rule : chaosService.getActiveRules()) {
            if (!rule.isActive()) continue;

            InterceptLayer target = rule.getTarget();
            if (target == InterceptLayer.TRANSPORT) continue;

            boolean blobScopeMatch =
                    rule.getScopes().stream()
                            .filter(s -> s instanceof BlobScope)
                            .allMatch(
                                    s ->
                                            ((BlobScope) s).blobFilter(blobName)
                                                    && ((BlobScope) s).matchesOperation("delete"));
            if (!blobScopeMatch) continue;

            try {
                rule.getExperiment().applyToBlob(blobName, threadPool);
            } catch (Exception e) {
                logger.error("Chaos blob injection failed for: {}", blobName, e);
                throw e;
            }
        }
    }

    /** Not implemented. Throws {@link UnsupportedOperationException}. */
    @Override
    public Map<String, BlobMetadata> interceptListBlobs() throws Exception {
        throw new UnsupportedOperationException("Interceptor must implement list interception");
    }
}
