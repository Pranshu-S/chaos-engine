package org.opensearch.chaos.plugin.trace;

import org.opensearch.cluster.node.DiscoveryNode;
import org.opensearch.cluster.service.ClusterService;
import org.opensearch.common.inject.Inject;

import java.util.*;
import java.util.concurrent.locks.ReentrantLock;

public class TracingService {
    private static final int DEFAULT_CAPACITY = 10_000; // per node
    private final ClusterService clusterService;
    private final Deque<TraceSpan> ring = new ArrayDeque<>(DEFAULT_CAPACITY);
    private final ReentrantLock lock = new ReentrantLock();
    private volatile int capacity = DEFAULT_CAPACITY;

    @Inject
    public TracingService(ClusterService clusterService) {
        this.clusterService = clusterService;
    }

    public void addOutboundSpan(String action, DiscoveryNode target,
                                long startMs, long durationMs, boolean ok, String error) {
        final DiscoveryNode src = clusterService.localNode();
        final TraceSpan s = new TraceSpan(
                startMs, Math.max(0,durationMs), "outbound", action,
                src.getId(), src.getName(), target.getId(), target.getName(),
                ok, error);
        push(s);
    }

    private void push(TraceSpan s) {
        lock.lock();
        try {
            while (ring.size() >= capacity) ring.removeFirst();
            ring.addLast(s);
        } finally {
            lock.unlock();
        }
    }

    public List<TraceSpan> snapshot(long sinceMs, String actionPrefixOrGlob,
                                    String direction, String nodeIdOrName, int limit) {
        final boolean anyAct = actionPrefixOrGlob == null || actionPrefixOrGlob.isEmpty();
        final boolean anyDir = direction == null || direction.isEmpty();
        final boolean anyNode = nodeIdOrName == null || nodeIdOrName.isEmpty();

        List<TraceSpan> out = new ArrayList<>(Math.min(limit, 1024));
        lock.lock();
        try {
            Iterator<TraceSpan> it = ring.descendingIterator(); // newest first
            while (it.hasNext() && out.size() < limit) {
                TraceSpan s = it.next();
                if (s.startMs < sinceMs) break;
                if (!anyDir && !direction.equals(s.direction)) continue;
                if (!anyNode && !(nodeIdOrName.equals(s.srcId) || nodeIdOrName.equals(s.srcName)
                        || nodeIdOrName.equals(s.dstId) || nodeIdOrName.equals(s.dstName))) continue;
                if (!anyAct && !globMatch(actionPrefixOrGlob, s.action)) continue;
                out.add(s);
            }
        } finally {
            lock.unlock();
        }
        Collections.reverse(out); // ascending time
        return out;
    }

    private static boolean globMatch(String glob, String value) {
        if (glob.indexOf('*') < 0 && glob.indexOf('?') < 0) {
            return value.startsWith(glob); // convenience
        }
        String regex = glob.replace(".", "\\.").replace("*", ".*").replace("?", ".");
        return value.matches(regex);
    }
}
