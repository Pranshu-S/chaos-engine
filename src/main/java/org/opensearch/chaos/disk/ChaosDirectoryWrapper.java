/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.disk;

import java.io.IOException;
import java.util.Collection;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.FilterDirectory;
import org.apache.lucene.store.IOContext;
import org.apache.lucene.store.IndexInput;
import org.apache.lucene.store.IndexOutput;
import org.opensearch.chaos.service.ChaosService;
import org.opensearch.chaos.state.ChaosRule;
import org.opensearch.chaos.state.InterceptLayer;
import org.opensearch.threadpool.ThreadPool;

/**
 * A Lucene {@link FilterDirectory} wrapper that intercepts disk I/O operations and applies chaos
 * experiments targeting the DISK layer.
 */
public class ChaosDirectoryWrapper extends FilterDirectory {

    private static final Logger logger = LogManager.getLogger(ChaosDirectoryWrapper.class);
    private final ChaosService chaosService;
    private final ThreadPool threadPool;
    private final String indexName;

    public ChaosDirectoryWrapper(
            Directory delegate, ChaosService chaosService, ThreadPool threadPool, String indexName) {
        super(delegate);
        this.chaosService = chaosService;
        this.threadPool = threadPool;
        this.indexName = indexName;
    }

    @Override
    public IndexOutput createOutput(String name, IOContext context) throws IOException {
        String operation = determineWriteOperation(context);
        applyDiskChaos(name, operation);
        return in.createOutput(name, context);
    }

    @Override
    public void sync(Collection<String> names) throws IOException {
        for (String name : names) {
            applyDiskChaos(name, "fsync");
        }
        in.sync(names);
    }

    @Override
    public IndexInput openInput(String name, IOContext context) throws IOException {
        applyDiskChaos(name, "read");
        return in.openInput(name, context);
    }

    private String determineWriteOperation(IOContext context) {
        if (context.mergeInfo() != null) return "merge";
        if (context.flushInfo() != null) return "flush";
        return "write";
    }

    private void applyDiskChaos(String fileName, String operation) throws IOException {
        List<ChaosRule> rules = chaosService.getActiveRulesForLayer(InterceptLayer.DISK);
        for (ChaosRule rule : rules) {
            if (!rule.isActive()) continue;

            List<DiskScope> diskScopes =
                    rule.getScopes().stream()
                            .filter(s -> s instanceof DiskScope)
                            .map(s -> (DiskScope) s)
                            .toList();

            if (!diskScopes.isEmpty()
                    && !diskScopes.stream().allMatch(s -> s.matchesOperation(operation))) {
                continue;
            }

            try {
                rule.getExperiment().applyToDisk(fileName, operation, threadPool);
            } catch (IOException e) {
                throw e;
            } catch (Exception e) {
                throw new IOException("Chaos disk experiment failed", e);
            }
        }
    }
}
