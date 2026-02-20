package org.opensearch.chaos.service;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.opensearch.chaos.state.ChaosMetadata;
import org.opensearch.chaos.state.ChaosRule;
import org.opensearch.chaos.transport.DeleteChaosRuleAction;
import org.opensearch.chaos.transport.DeleteChaosRuleRequest;
import org.opensearch.client.Client;
import org.opensearch.cluster.ClusterState;
import org.opensearch.cluster.ClusterChangedEvent;
import org.opensearch.cluster.ClusterStateListener;
import org.opensearch.cluster.metadata.Metadata;
import org.opensearch.cluster.service.ClusterService;
import org.opensearch.common.inject.Inject;
import org.opensearch.common.unit.TimeValue;
import org.opensearch.threadpool.ThreadPool;
import org.opensearch.threadpool.Scheduler;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

public class ChaosService implements ClusterStateListener {

    private static final Logger log = LogManager.getLogger(ChaosService.class);
    private final AtomicReference<List<ChaosRule>> activeRules = new AtomicReference<>(List.of());
    private final AtomicBoolean forceDisabled = new AtomicBoolean(false);
    private final ClusterService clusterService;
    private final Client client;
    private final Scheduler.Cancellable expiryTask;

    public List<ChaosRule> getActiveRules() {
        if (forceDisabled.get()) {
            return List.of();
        }
        return activeRules.get();
    }

    public void forceStopAll() {
        log.warn("Force stopping all chaos experiments on this node");
        forceDisabled.set(true);

        clusterService.submitStateUpdateTask("chaos_force_stop_all",
                new org.opensearch.cluster.ClusterStateUpdateTask(org.opensearch.common.Priority.URGENT) {
                    @Override
                    public ClusterState execute(ClusterState current) {
                        ChaosMetadata meta = ChaosMetadata.get(current);
                        if (meta == null || meta.getRules().isEmpty()) {
                            return current;
                        }
                        Metadata.Builder md = Metadata.builder(current.metadata())
                                .putCustom(ChaosMetadata.NAME, new ChaosMetadata(List.of()));
                        return ClusterState.builder(current).metadata(md).build();
                    }

                    @Override
                    public void onFailure(String source, Exception e) {
                        log.error("Failed to clear chaos rules from cluster state during force stop", e);
                    }

                    @Override
                    public void clusterStateProcessed(String source, ClusterState oldState, ClusterState newState) {
                        log.info("All chaos rules cleared from cluster state");
                    }
                }
        );
    }

    public void enableChaos() {
        log.info("Re-enabling chaos experiments on this node");
        forceDisabled.set(false);
    }

    @Inject
    public ChaosService(ClusterService clusterService, Client client, ThreadPool threadPool) {
        this.clusterService = clusterService;
        this.client = client;
        
        clusterService.addListener(this);
        
        // Start expiry checker
        this.expiryTask = threadPool.scheduleWithFixedDelay(
            this::checkExpiredRules,
            TimeValue.timeValueSeconds(5),
            ThreadPool.Names.GENERIC
        );
        
        log.info("Chaos Plugin started Successfully");
    }
    
    public void close() {
        if (expiryTask != null) {
            expiryTask.cancel();
        }
    }
    
    private void checkExpiredRules() {
        try {
            ClusterState state = clusterService.state();
            ChaosMetadata meta = ChaosMetadata.get(state);
            if (meta == null || meta.getRules().isEmpty()) {
                return;
            }

            for (ChaosRule rule : meta.getRules()) {
//                if (!rule.isActive()) {
//                    log.info("Deleting expired chaos rule: {}", rule.getId());
//                    client.execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(rule.getId()));
//                }
                if (System.currentTimeMillis() > rule.getEndTimestamp()) {
                    log.info("Deleting expired chaos rule: {}", rule.getId());
                    client.execute(DeleteChaosRuleAction.INSTANCE, new DeleteChaosRuleRequest(rule.getId()));
                }
            }
        } catch (Exception e) {
            log.error("Error checking expired chaos rules", e);
        }
    }

    @Override
    public void clusterChanged(ClusterChangedEvent event) {
        updateFromState(event.state());
    }

    private void updateFromState(ClusterState state) {
        var meta = ChaosMetadata.get(state);
        if (meta == null || meta.getRules() == null) {
            log.info("No Chaos rules set");
            activeRules.set(List.of());
            return;
        }

        List<ChaosRule> permittedRules = meta.getRules().stream()
                .toList();

        activeRules.set(permittedRules);
        log.info("Chaos Plugin applied {} active rules", permittedRules.size());
    }
}
