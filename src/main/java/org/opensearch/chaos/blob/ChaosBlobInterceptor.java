/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.blob;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.opensearch.common.blobstore.BlobContainerInterceptor;
import org.opensearch.common.blobstore.BlobMetadata;
import org.opensearch.chaos.service.ChaosService;
import org.opensearch.common.unit.TimeValue;
import org.opensearch.threadpool.Scheduler;

import java.io.InputStream;
import java.util.Map;

import org.opensearch.threadpool.ThreadPool;

public class ChaosBlobInterceptor implements BlobContainerInterceptor {

    private static final Logger logger = LogManager.getLogger(ChaosBlobInterceptor.class);
    private final ChaosService chaosService;
    private final Scheduler.Cancellable statusTask;

    private final BlobOperationLogger opLogger;

    public ChaosBlobInterceptor(ChaosService chaosService, ThreadPool threadPool) {
        this.chaosService = chaosService;
        this.opLogger = new BlobOperationLogger(threadPool, 60);
        logger.info("ChaosBlobInterceptor initialized with ChaosService");

        this.statusTask = threadPool.scheduleWithFixedDelay(
                this::logStatus,
                TimeValue.timeValueSeconds(30),
                ThreadPool.Names.GENERIC

        );
    }

    private void logStatus() {
        int activeRules = chaosService.getActiveRules().size();
        logger.debug("ChaosBlobInterceptor status check - active chaos rules: {}", activeRules);
    }

    @Override
    public InputStream interceptReadBlob(String blobName, InputStream originalStream) throws Exception {

        long start = System.nanoTime();
        boolean chaosApplied = false;

        for (var rule : chaosService.getActiveRules()) {
            if (!rule.isActive()) continue;

            String target = rule.getTarget();
            if ("transport".equals(target)) continue;

            boolean blobScopeMatch = rule.getScopes().stream()
                    .filter(s -> s instanceof BlobScope)
                    .allMatch(s -> ((BlobScope) s).matchesBlob(blobName) && ((BlobScope) s).matchesOperation("read"));
            if (!blobScopeMatch) continue;

            chaosApplied = true;

            try {
                long chaosStart = System.currentTimeMillis();
                rule.getExperiment().applyToBlob(blobName);
                long chaosMs = System.currentTimeMillis() - chaosStart;
                logger.info("Chaos applied: op=read, blob={}, duration={}ms", blobName, chaosMs);
            } catch (Exception e) {
                logger.error("Chaos blob injection failed for: {}", blobName, e);
                throw e;
            }
        }

        long durationMs = (System.nanoTime() - start) / 1_000_000;
        opLogger.record(blobName, "read", chaosApplied, durationMs);

        return originalStream;
    }

    @Override
    public void interceptWriteBlob(String blobName, InputStream inputStream, long blobSize, boolean failIfAlreadyExist) {

        long start = System.nanoTime();
        boolean chaosApplied = false;

        for (var rule : chaosService.getActiveRules()) {
            if (!rule.isActive()) continue;

            String target = rule.getTarget();
            if ("transport".equals(target)) continue;

            boolean blobScopeMatch = rule.getScopes().stream()
                    .filter(s -> s instanceof BlobScope)
                    .allMatch(s -> ((BlobScope) s).matchesBlob(blobName) && ((BlobScope) s).matchesOperation("write"));
            if (!blobScopeMatch) continue;

            chaosApplied = true;

            try {
                logger.info("Chaos Happening at Blob-Level");
                long chaosStart = System.currentTimeMillis();
                rule.getExperiment().applyToBlob(blobName);
                long chaosMs = System.currentTimeMillis() - chaosStart;
                logger.info("Chaos applied: op=write, blob={}, duration={}ms", blobName, chaosMs);
            } catch (Exception e) {
                logger.error("Chaos blob injection failed for: {}", blobName, e);
                throw new RuntimeException(e);
            }
        }

        long durationMs = (System.nanoTime() - start) / 1_000_000;
        opLogger.record(blobName, "write", chaosApplied, durationMs);

    }

    @Override
    public void interceptDeleteBlob(String blobName) throws Exception {

        long start = System.nanoTime();
        boolean chaosApplied = false;

        for (var rule : chaosService.getActiveRules()) {
            if (!rule.isActive()) continue;

            String target = rule.getTarget();
            if ("transport".equals(target)) continue;

            boolean blobScopeMatch = rule.getScopes().stream()
                    .filter(s -> s instanceof BlobScope)
                    .allMatch(s -> ((BlobScope) s).matchesBlob(blobName) && ((BlobScope) s).matchesOperation("delete"));
            if (!blobScopeMatch) continue;

            chaosApplied = true;

            try {
                long chaosStart = System.currentTimeMillis();
                rule.getExperiment().applyToBlob(blobName);
                long chaosMs = System.currentTimeMillis() - chaosStart;
                logger.info("Chaos applied: op=delete, blob={}, duration={}ms", blobName, chaosMs);
            } catch (Exception e) {
                logger.error("Chaos blob injection failed for: {}", blobName, e);
                throw e;
            }
        }

        long durationMs = (System.nanoTime() - start) / 1_000_000;
        opLogger.record(blobName, "delete", chaosApplied, durationMs);

    }

    @Override
    public Map<String, BlobMetadata> interceptListBlobs() throws Exception {
        throw new UnsupportedOperationException("Interceptor must implement list interception");
    }
}
