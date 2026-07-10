/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.disk;

import java.io.IOException;
import java.nio.file.Path;
import java.util.function.Supplier;

import org.apache.lucene.store.Directory;
import org.apache.lucene.store.FSDirectory;
import org.apache.lucene.store.LockFactory;
import org.opensearch.chaos.service.ChaosService;
import org.opensearch.index.IndexSettings;
import org.opensearch.index.shard.ShardPath;
import org.opensearch.plugins.IndexStorePlugin;
import org.opensearch.threadpool.ThreadPool;

/**
 * A {@link IndexStorePlugin.DirectoryFactory} that wraps the default filesystem directory with a
 * {@link ChaosDirectoryWrapper} to inject disk-level chaos experiments.
 */
public class ChaosDirectoryFactory implements IndexStorePlugin.DirectoryFactory {

    private final Supplier<ChaosService> chaosServiceSupplier;
    private final Supplier<ThreadPool> threadPoolSupplier;

    public ChaosDirectoryFactory(
            Supplier<ChaosService> chaosServiceSupplier,
            Supplier<ThreadPool> threadPoolSupplier) {
        this.chaosServiceSupplier = chaosServiceSupplier;
        this.threadPoolSupplier = threadPoolSupplier;
    }

    @Override
    public Directory newDirectory(IndexSettings indexSettings, ShardPath shardPath)
            throws IOException {
        Path dataPath = shardPath.resolveIndex();
        Directory fsDirectory = FSDirectory.open(dataPath);
        String indexName = indexSettings.getIndex().getName();
        return new ChaosDirectoryWrapper(
                fsDirectory, chaosServiceSupplier.get(), threadPoolSupplier.get(), indexName);
    }

    @Override
    public Directory newFSDirectory(Path location, LockFactory lockFactory, IndexSettings indexSettings)
            throws IOException {
        Directory fsDirectory = FSDirectory.open(location, lockFactory);
        String indexName = indexSettings.getIndex().getName();
        return new ChaosDirectoryWrapper(
                fsDirectory, chaosServiceSupplier.get(), threadPoolSupplier.get(), indexName);
    }
}
