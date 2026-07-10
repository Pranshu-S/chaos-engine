/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.plugin;

import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.opensearch.action.ActionRequest;
import org.opensearch.chaos.blob.ChaosBlobInterceptor;
import org.opensearch.chaos.disk.ChaosDirectoryFactory;
import org.opensearch.chaos.net.ChaosTransportInterceptor;
import org.opensearch.chaos.net.TraceTransportInterceptor;
import org.opensearch.chaos.rest.RestDeleteChaosRuleAction;
import org.opensearch.chaos.rest.RestEnableChaosAction;
import org.opensearch.chaos.rest.RestForceStopChaosAction;
import org.opensearch.chaos.rest.RestGetTraceAction;
import org.opensearch.chaos.rest.RestListChaosRulesAction;
import org.opensearch.chaos.rest.RestListTracesAction;
import org.opensearch.chaos.rest.RestPutChaosRuleAction;
import org.opensearch.chaos.rest.RestStartTraceAction;
import org.opensearch.chaos.rest.RestStopTraceAction;
import org.opensearch.chaos.service.ChaosService;
import org.opensearch.chaos.service.TraceService;
import org.opensearch.chaos.settings.ChaosSettings;
import org.opensearch.chaos.state.ChaosMetadata;
import org.opensearch.chaos.state.TraceMetadata;
import org.opensearch.chaos.transport.DeleteChaosRuleAction;
import org.opensearch.chaos.transport.PutChaosRuleAction;
import org.opensearch.chaos.transport.TransportDeleteChaosRuleAction;
import org.opensearch.chaos.transport.TransportPutChaosRuleAction;
import org.opensearch.cluster.metadata.IndexNameExpressionResolver;
import org.opensearch.cluster.metadata.Metadata;
import org.opensearch.cluster.node.DiscoveryNodes;
import org.opensearch.cluster.service.ClusterService;
import org.opensearch.common.blobstore.BlobContainerInterceptor;
import org.opensearch.common.settings.ClusterSettings;
import org.opensearch.common.settings.IndexScopedSettings;
import org.opensearch.common.settings.Setting;
import org.opensearch.common.settings.Settings;
import org.opensearch.common.settings.SettingsFilter;
import org.opensearch.common.util.concurrent.ThreadContext;
import org.opensearch.core.action.ActionResponse;
import org.opensearch.core.common.io.stream.NamedWriteableRegistry;
import org.opensearch.core.xcontent.NamedXContentRegistry;
import org.opensearch.env.Environment;
import org.opensearch.env.NodeEnvironment;
import org.opensearch.plugins.ActionPlugin;
import org.opensearch.plugins.BlobContainerInterceptorPlugin;
import org.opensearch.plugins.IndexStorePlugin;
import org.opensearch.plugins.NetworkPlugin;
import org.opensearch.plugins.Plugin;
import org.opensearch.repositories.RepositoriesService;
import org.opensearch.rest.RestController;
import org.opensearch.rest.RestHandler;
import org.opensearch.script.ScriptService;
import org.opensearch.threadpool.ThreadPool;
import org.opensearch.transport.TransportInterceptor;
import org.opensearch.transport.client.Client;
import org.opensearch.watcher.ResourceWatcherService;

/**
 * ChaosPlugin is an OpenSearch plugin that introduces controllable latency into the transport layer
 * for chaos testing. It implements both {@link org.opensearch.plugins.ActionPlugin} and {@link
 * org.opensearch.plugins.NetworkPlugin} to integrate with the cluster’s extensibility points:
 *
 * <ul>
 *   <li><b>ActionPlugin</b> – provides custom transport actions and REST endpoints to start, stop,
 *       and query chaos state, enabling users to control chaos injection via standard OpenSearch
 *       APIs.
 *   <li><b>NetworkPlugin</b> – registers a {@link org.opensearch.transport.TransportInterceptor}
 *       that wraps transport requests and applies artificial delays, thereby simulating network
 *       latency in real cluster communications.
 * </ul>
 *
 * Together, these interfaces allow the plugin to expose user-facing APIs for managing chaos
 * ChaosExperiment, while also injecting behavior directly into the node’s networking layer.
 */
public class ChaosPlugin extends Plugin
        implements ActionPlugin, NetworkPlugin, BlobContainerInterceptorPlugin, IndexStorePlugin {

    private ChaosService chaosService;
    private TraceService traceService;
    private ThreadPool threadPool;
    private static final Logger logger = LogManager.getLogger(ChaosPlugin.class);

    @Override
    public Collection<Object> createComponents(
            Client client,
            ClusterService clusterService,
            ThreadPool threadPool,
            ResourceWatcherService resourceWatcherService,
            ScriptService scriptService,
            NamedXContentRegistry xContentRegistry,
            Environment environment,
            NodeEnvironment nodeEnvironment,
            NamedWriteableRegistry namedWriteableRegistry,
            IndexNameExpressionResolver indexNameExpressionResolver,
            Supplier<RepositoriesService> repositoriesServiceSupplier) {

        this.chaosService = new ChaosService(clusterService, client, threadPool);
        this.traceService = new TraceService(clusterService, client, threadPool);
        this.threadPool = threadPool;
        return List.of(this.chaosService, this.traceService);
    }

    @Override
    public List<Setting<?>> getSettings() {
        return ChaosSettings.allSettings();
    }

    @Override
    public java.util.List<NamedWriteableRegistry.Entry> getNamedWriteables() {
        return java.util.List.of(
                new NamedWriteableRegistry.Entry(
                        Metadata.Custom.class, ChaosMetadata.NAME, ChaosMetadata::new),
                new NamedWriteableRegistry.Entry(
                        org.opensearch.cluster.NamedDiff.class,
                        ChaosMetadata.NAME,
                        ChaosMetadata::readDiffFrom),
                new NamedWriteableRegistry.Entry(
                        Metadata.Custom.class, TraceMetadata.NAME, TraceMetadata::new),
                new NamedWriteableRegistry.Entry(
                        org.opensearch.cluster.NamedDiff.class,
                        TraceMetadata.NAME,
                        TraceMetadata::readDiffFrom));
    }

    @Override
    public java.util.List<TransportInterceptor> getTransportInterceptors(
            NamedWriteableRegistry namedWriteableRegistry, ThreadContext threadContext) {
        return java.util.List.of(
                new ChaosTransportInterceptor(chaosService, threadPool),
                new TraceTransportInterceptor(traceService));
    }

    @Override
    public List<ActionHandler<? extends ActionRequest, ? extends ActionResponse>> getActions() {
        return List.of(
                new ActionHandler<>(PutChaosRuleAction.INSTANCE, TransportPutChaosRuleAction.class),
                new ActionHandler<>(
                        DeleteChaosRuleAction.INSTANCE, TransportDeleteChaosRuleAction.class));
    }

    @Override
    public List<RestHandler> getRestHandlers(
            Settings settings,
            RestController restController,
            ClusterSettings clusterSettings,
            IndexScopedSettings indexScopedSettings,
            SettingsFilter settingsFilter,
            IndexNameExpressionResolver indexNameExpressionResolver,
            Supplier<DiscoveryNodes> nodesInCluster) {
        return List.of(
                new RestPutChaosRuleAction(),
                new RestListChaosRulesAction(),
                new RestDeleteChaosRuleAction(),
                new RestForceStopChaosAction(chaosService),
                new RestEnableChaosAction(chaosService),
                new RestStartTraceAction(traceService),
                new RestListTracesAction(traceService),
                new RestGetTraceAction(traceService),
                new RestStopTraceAction(traceService));
    }

    /** Returns a {@link ChaosBlobInterceptor} to inject faults into blob store operations. */
    @Override
    public List<BlobContainerInterceptor> getBlobContainerInterceptors() {
        logger.debug("ChaosPlugin: getBlobContainerInterceptors() called");
        return List.of(new ChaosBlobInterceptor(chaosService, threadPool));
    }

    /** Returns a directory factory that wraps Lucene directories for disk-level chaos injection. */
    @Override
    public java.util.Map<String, IndexStorePlugin.DirectoryFactory> getDirectoryFactories() {
        return java.util.Map.of(
                "chaos", new ChaosDirectoryFactory(() -> chaosService, () -> threadPool));
    }
}
