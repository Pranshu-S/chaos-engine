package org.opensearch.chaos.plugin;

import org.opensearch.chaos.plugin.net.LatencyTransportInterceptor;
import org.opensearch.chaos.plugin.rest.RestGetChaosStateAction;
import org.opensearch.chaos.plugin.rest.RestStartChaosLatencyAction;
import org.opensearch.chaos.plugin.state.ChaosLatencyMetadata;
import org.opensearch.chaos.plugin.transport.StartChaosLatencyAction;
import org.opensearch.chaos.plugin.transport.TransportStartChaosLatencyAction;
import org.opensearch.client.Client;
import org.opensearch.cluster.NamedDiff;
import org.opensearch.cluster.metadata.IndexNameExpressionResolver;
import org.opensearch.cluster.metadata.Metadata;
import org.opensearch.cluster.node.DiscoveryNodes;
import org.opensearch.cluster.service.ClusterService;
import org.opensearch.common.settings.*;
import org.opensearch.core.ParseField;
import org.opensearch.core.common.io.stream.NamedWriteableRegistry;
import org.opensearch.core.xcontent.NamedXContentRegistry;
import org.opensearch.core.xcontent.XContentParser;
import org.opensearch.env.Environment;
import org.opensearch.env.NodeEnvironment;
import org.opensearch.plugins.ActionPlugin;
import org.opensearch.plugins.NetworkPlugin;
import org.opensearch.plugins.Plugin;
import org.opensearch.repositories.RepositoriesService;
import org.opensearch.rest.RestController;
import org.opensearch.rest.RestHandler;
import org.opensearch.script.ScriptService;
import org.opensearch.common.util.concurrent.ThreadContext;
import org.opensearch.threadpool.ThreadPool;
import org.opensearch.transport.TransportInterceptor;
import org.opensearch.watcher.ResourceWatcherService;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

public class ChaosPlugin extends Plugin implements ActionPlugin, NetworkPlugin {

    public static final Setting<Long> CHAOS_LATENCY_MS =
            Setting.longSetting("chaos.latency_ms", 0L, 0L, Setting.Property.NodeScope);

    private volatile ThreadPool threadPool;
    private volatile long latencyMs;
    private volatile ChaosService chaosService;
    private TransportInterceptor latencyInterceptor;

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

        this.threadPool = threadPool;

        Settings nodeSettings = environment.settings();
        this.latencyMs = CHAOS_LATENCY_MS.get(nodeSettings);
        this.chaosService = new ChaosService(clusterService);
        this.latencyInterceptor = new LatencyTransportInterceptor(this.chaosService, this.threadPool);

        return Collections.emptyList();
    }

    @Override
    public List<Setting<?>> getSettings() {
        return List.of(CHAOS_LATENCY_MS);
    }


    @Override
    public java.util.List<NamedWriteableRegistry.Entry> getNamedWriteables() {
        return java.util.List.of(
                // Custom reader
                new NamedWriteableRegistry.Entry(
                        Metadata.Custom.class,
                        ChaosLatencyMetadata.NAME,
                        in -> new ChaosLatencyMetadata((org.opensearch.core.common.io.stream.StreamInput) in)
                ),
                // Diff reader
                new NamedWriteableRegistry.Entry(
                        NamedDiff.class,
                        ChaosLatencyMetadata.NAME,
                        in -> ChaosLatencyMetadata.readDiffFrom((org.opensearch.core.common.io.stream.StreamInput) in)
                )
        );
    }

    @Override
    public java.util.List<TransportInterceptor> getTransportInterceptors(
            NamedWriteableRegistry namedWriteableRegistry, ThreadContext threadContext) {
        return java.util.List.of(this.latencyInterceptor);
    }

    // actions
    @Override
    public List<ActionHandler<? extends org.opensearch.action.ActionRequest, ? extends org.opensearch.core.action.ActionResponse>> getActions() {
        return List.of(new ActionHandler<>(StartChaosLatencyAction.INSTANCE, TransportStartChaosLatencyAction.class));
    }

    // REST
    @Override
    public List<RestHandler> getRestHandlers(Settings settings, RestController restController, ClusterSettings clusterSettings, IndexScopedSettings indexScopedSettings, SettingsFilter settingsFilter, IndexNameExpressionResolver indexNameExpressionResolver, Supplier<DiscoveryNodes> nodesInCluster) {
        return List.of(new RestStartChaosLatencyAction(), new RestGetChaosStateAction());
    }

}
