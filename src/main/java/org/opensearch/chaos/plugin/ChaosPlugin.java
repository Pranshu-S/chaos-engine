package org.opensearch.chaos.plugin;

import org.opensearch.chaos.plugin.net.LatencyTransportInterceptor;
import org.opensearch.chaos.plugin.net.TracingTransportInterceptor;
import org.opensearch.chaos.plugin.rest.RestGetChaosStateAction;
import org.opensearch.chaos.plugin.rest.RestStartChaosLatencyAction;
import org.opensearch.chaos.plugin.state.ChaosLatencyMetadata;
import org.opensearch.chaos.plugin.trace.FetchTracesAction;
import org.opensearch.chaos.plugin.trace.TracingService;
import org.opensearch.chaos.plugin.trace.TransportFetchTracesAction;
import org.opensearch.chaos.plugin.transport.*;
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
    private TracingService tracing;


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
            org.opensearch.cluster.metadata.IndexNameExpressionResolver indexNameExpressionResolver,
            java.util.function.Supplier<org.opensearch.repositories.RepositoriesService> repositoriesServiceSupplier) {

        this.threadPool = threadPool;
        this.chaosService = new ChaosService(clusterService);     // <-- build once here
        this.tracing = new org.opensearch.chaos.plugin.trace.TracingService(clusterService);
        return java.util.List.of(chaosService, tracing);                   // <-- bind for Guice injection
    }

    @Override
    public List<Setting<?>> getSettings() {
        return List.of(CHAOS_LATENCY_MS);
    }


    @Override
    public java.util.List<NamedWriteableRegistry.Entry> getNamedWriteables() {
        return java.util.List.of(
                // NEW: Chaos rules list
                new NamedWriteableRegistry.Entry(
                        org.opensearch.cluster.metadata.Metadata.Custom.class,
                        org.opensearch.chaos.plugin.state.ChaosMetadata.NAME,
                        in -> new org.opensearch.chaos.plugin.state.ChaosMetadata(
                                (org.opensearch.core.common.io.stream.StreamInput) in)
                ),
                new NamedWriteableRegistry.Entry(
                        org.opensearch.cluster.NamedDiff.class,
                        org.opensearch.chaos.plugin.state.ChaosMetadata.NAME,
                        in -> org.opensearch.chaos.plugin.state.ChaosMetadata.readDiffFrom(
                                (org.opensearch.core.common.io.stream.StreamInput) in)
                ),

                // OLD: single-latency custom (read/migrate if present)
                new NamedWriteableRegistry.Entry(
                        org.opensearch.cluster.metadata.Metadata.Custom.class,
                        org.opensearch.chaos.plugin.state.ChaosLatencyMetadata.NAME,
                        in -> new org.opensearch.chaos.plugin.state.ChaosLatencyMetadata(
                                (org.opensearch.core.common.io.stream.StreamInput) in)
                ),
                new NamedWriteableRegistry.Entry(
                        org.opensearch.cluster.NamedDiff.class,
                        org.opensearch.chaos.plugin.state.ChaosLatencyMetadata.NAME,
                        in -> org.opensearch.chaos.plugin.state.ChaosLatencyMetadata.readDiffFrom(
                                (org.opensearch.core.common.io.stream.StreamInput) in)
                )
        );
    }


    @Override
    public java.util.List<TransportInterceptor> getTransportInterceptors(
            NamedWriteableRegistry namedWriteableRegistry, ThreadContext threadContext) {
        return java.util.List.of(
                new LatencyTransportInterceptor(chaosService, threadPool),
                new TracingTransportInterceptor(threadPool, tracing)
                );
    }

    @Override
    public java.util.List<ActionHandler<?, ?>> getActions() {
        return java.util.List.of(
                new ActionHandler<>(org.opensearch.chaos.plugin.transport.StartChaosRuleAction.INSTANCE,
                        org.opensearch.chaos.plugin.transport.TransportStartChaosRuleAction.class),
                new ActionHandler<>(org.opensearch.chaos.plugin.transport.ForceStopRulesAction.INSTANCE,
                        org.opensearch.chaos.plugin.transport.TransportForceStopRulesAction.class),
                new ActionHandler<>(FetchTracesAction.INSTANCE, TransportFetchTracesAction.class)
        );
    }

    // REST
    @Override
    public List<RestHandler> getRestHandlers(Settings settings, RestController restController, ClusterSettings clusterSettings, IndexScopedSettings indexScopedSettings, SettingsFilter settingsFilter, IndexNameExpressionResolver indexNameExpressionResolver, Supplier<DiscoveryNodes> nodesInCluster) {
        return List.of(
                new RestStartChaosLatencyAction(), new RestGetChaosStateAction(),
                new org.opensearch.chaos.plugin.rest.RestCreateChaosRuleAction(),
                new org.opensearch.chaos.plugin.rest.RestListChaosRulesAction(),
                new org.opensearch.chaos.plugin.rest.RestForceStopChaosAction(),
                new org.opensearch.chaos.plugin.rest.RestGetTraceSpansAction(),
                new org.opensearch.chaos.plugin.rest.RestGetTraceSvgAction());
    }

}
