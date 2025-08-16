package org.opensearch.chaos.plugin;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.opensearch.cluster.ClusterChangedEvent;
import org.opensearch.cluster.ClusterState;
import org.opensearch.cluster.ClusterStateListener;
import org.opensearch.cluster.node.DiscoveryNode;
import org.opensearch.cluster.service.ClusterService;
import org.opensearch.chaos.plugin.state.ChaosLatencyMetadata;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class ChaosService implements ClusterStateListener {
    private static final Logger log = LogManager.getLogger(ChaosService.class);

    /** Immutable runtime config */
    private static final class Runtime {
        final long delayMs;
        final long expiresAt;
        final String direction; // null or "outbound"/"inbound"/"both"
        final NodeMatcher nodeMatcher;   // never null
        final ActionMatcher actionMatcher; // never null
        Runtime(long d, long e, String dir, NodeMatcher n, ActionMatcher a) {
            this.delayMs=d; this.expiresAt=e; this.direction=dir; this.nodeMatcher=n; this.actionMatcher=a;
        }
    }

    private interface NodeMatcher { boolean test(DiscoveryNode n); }
    private interface ActionMatcher { boolean test(String action); }

    private final AtomicReference<Runtime> current = new AtomicReference<>(
            new Runtime(0, 0, null, n -> true, a -> true));

    public ChaosService(ClusterService clusterService) {
        clusterService.addListener(this);
        final ClusterState initial = clusterService.state();
        if (initial != null) updateFromState(initial);
    }

    @Override public void clusterChanged(ClusterChangedEvent event) { updateFromState(event.state()); }

    private void updateFromState(ClusterState state) {
        var meta = ChaosLatencyMetadata.get(state);
        if (meta == null) {
            current.set(new Runtime(0,0,null, n->true, a->true));
            if (log.isDebugEnabled()) log.debug("CHAOS state cleared");
            return;
        }
        NodeMatcher nm = buildNodeMatcher(meta.selector()!=null ? meta.selector().nodes : null);
        ActionMatcher am = buildActionMatcher(meta.selector()!=null ? meta.selector().actions : null);
        String dir = meta.selector()!=null ? meta.selector().direction : null;
        current.set(new Runtime(meta.delayMs(), meta.expiresAt(), dir, nm, am));
        if (log.isDebugEnabled()) {
            log.debug("CHAOS state updated: delayMs={} expiresAt={} selector.dir={}",
                    meta.delayMs(), meta.expiresAt(), dir);
        }
    }

    private static NodeMatcher buildNodeMatcher(ChaosLatencyMetadata.NodeSel ns) {
        if (ns == null) return n -> true;
        final Set<String> ids   = ns.ids   == null ? null : Set.copyOf(ns.ids);
        final Set<String> names = ns.names == null ? null : Set.copyOf(ns.names);
        final Set<String> roles = ns.roles == null ? null : Set.copyOf(ns.roles);
        final var attrs = ns.attributes;

        return node -> {
            if (ids   != null && !ids.contains(node.getId())) return false;
            if (names != null && !names.contains(node.getName())) return false;
            if (roles != null) {
                var roleNames = node.getRoles().stream().map(r -> r.roleName()).collect(Collectors.toSet());
                if (!roleNames.containsAll(roles)) return false; // require all requested roles
            }
            if (attrs != null) {
                for (var e : attrs.entrySet()) {
                    String v = node.getAttributes().get(e.getKey());
                    if (v == null || !v.equals(e.getValue())) return false;
                }
            }
            return true;
        };
    }

    // ChaosService.java
    private static ActionMatcher buildActionMatcher(ChaosLatencyMetadata.ActionSel as) {
        if (as == null || as.allowGlobs == null || as.allowGlobs.isEmpty()) return a -> true;
        final java.util.List<java.util.regex.Pattern> patterns =
                as.allowGlobs.stream().map(ChaosService::globToRegex).toList();

        return action -> {
            final String base = action.replaceAll("\\[.*\\]$", ""); // strip trailing [phase/...]
            for (java.util.regex.Pattern p : patterns) {
                if (p.matcher(action).matches() || p.matcher(base).matches()) {
                    return true;
                }
            }
            return false;
        };
    }


    private static Pattern globToRegex(String glob) {
        StringBuilder sb = new StringBuilder("^");
        for (char c : glob.toCharArray()) {
            switch (c) {
                case '*': sb.append(".*"); break;
                case '?': sb.append('.');  break;
                case '.': case '(': case ')': case '+': case '|':
                case '^': case '$': case '@': case '%': case '{': case '}':
                case '[': case ']': case '\\':
                    sb.append('\\').append(c); break;
                default: sb.append(c);
            }
        }
        sb.append('$');
        return Pattern.compile(sb.toString());
    }

    /** returns delay to apply for this (action, targetNode, now); 0 if none */
    public long delayFor(String action, DiscoveryNode target, long nowMs) {
        Runtime r = current.get();
        if (r.delayMs <= 0 || nowMs >= r.expiresAt) return 0;
        // alpha: only outbound supported; if dir set to inbound only, skip
        if (r.direction != null && r.direction.equals("inbound")) return 0;
        if (!r.nodeMatcher.test(target)) return 0;
        if (!r.actionMatcher.test(action)) return 0;
        return r.delayMs;
    }
}
