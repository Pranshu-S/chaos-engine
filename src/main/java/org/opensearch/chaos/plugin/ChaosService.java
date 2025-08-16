package org.opensearch.chaos.plugin;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.opensearch.cluster.ClusterChangedEvent;
import org.opensearch.cluster.ClusterState;
import org.opensearch.cluster.ClusterStateListener;
import org.opensearch.cluster.service.ClusterService;
import java.util.concurrent.atomic.AtomicLong;

public class ChaosService implements ClusterStateListener {
    private final AtomicLong delayMs   = new AtomicLong(0);
    private final AtomicLong expiresAt = new AtomicLong(0);
    private static final Logger log = LogManager.getLogger(ChaosService.class);


    public ChaosService(ClusterService clusterService) {
        clusterService.addListener(this);
        // Seed only if a state is already available (sometimes null at boot)
        final ClusterState initial = clusterService.state();
        if (initial != null) {
            updateFromState(initial);
        }
    }

    @Override
    public void clusterChanged(ClusterChangedEvent event) {
        updateFromState(event.state());
    }

    private void updateFromState(ClusterState state) {
        var meta = org.opensearch.chaos.plugin.state.ChaosLatencyMetadata.get(state);
        if (meta != null) {
            delayMs.set(meta.delayMs());
            expiresAt.set(meta.expiresAt());
            if (log.isDebugEnabled()) {
                log.debug("CHAOS state updated: delayMs={} expiresAt={}", meta.delayMs(), meta.expiresAt());
            }
        } else {
            delayMs.set(0);
            expiresAt.set(0);
            if (log.isDebugEnabled()) {
                log.debug("CHAOS state cleared");
            }
        }
    }

    /** returns 0 if inactive */
    public long currentDelayIfActive(long nowMs) {
        long e = expiresAt.get();
        long d = delayMs.get();
        return (d > 0 && nowMs < e) ? d : 0;
    }
}
