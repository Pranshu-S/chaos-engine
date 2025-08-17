package org.opensearch.chaos.plugin;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.opensearch.chaos.plugin.state.ChaosMetadata;
import org.opensearch.chaos.plugin.state.ChaosRule;
import org.opensearch.cluster.ClusterChangedEvent;
import org.opensearch.cluster.ClusterState;
import org.opensearch.cluster.ClusterStateListener;
import org.opensearch.cluster.node.DiscoveryNode;
import org.opensearch.cluster.service.ClusterService;
import org.opensearch.common.inject.Inject;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class ChaosService implements ClusterStateListener {
    private static final Logger log = LogManager.getLogger(ChaosService.class);

    /** local, best-effort force-stop: suppressed rule IDs until the next cluster-state change */
    private final Set<String> suppressed = ConcurrentHashMap.newKeySet();

    /** compiled plan */
    private static final class RulePlan {
        final String id;
        final long expiresAt;
        final String direction; // nullable
        final NodeMatcher nodeMatcher;
        final ActionMatcher actionMatcher;
        final ChaosRule.Effect effect;

        RulePlan(String id, long expiresAt, String direction, NodeMatcher n, ActionMatcher a, ChaosRule.Effect effect) {
            this.id = id; this.expiresAt = expiresAt; this.direction = direction; this.nodeMatcher = n; this.actionMatcher = a; this.effect = effect;
        }
    }

    private interface NodeMatcher { boolean test(DiscoveryNode n); }
    private interface ActionMatcher { boolean test(String action); }

    private final AtomicReference<List<RulePlan>> plan = new AtomicReference<>(List.of());

    @Inject
    public ChaosService(ClusterService clusterService) {
        clusterService.addListener(this);
        ClusterState initial = clusterService.state();
        if (initial != null) updateFromState(initial);
    }

    @Override public void clusterChanged(ClusterChangedEvent event) { suppressed.clear(); updateFromState(event.state()); }

    private void updateFromState(ClusterState state) {
        var meta = ChaosMetadata.get(state);
        List<RulePlan> compiled = new ArrayList<>();
        if (meta != null && meta.rules() != null) {
            for (ChaosRule r : meta.rules()) {
                if (r.status != ChaosRule.Status.ENABLED) continue;
                if (suppressed.contains(r.id)) continue;
                NodeMatcher nm = buildNodeMatcher(r.selector == null ? null : r.selector.nodes);
                ActionMatcher am = buildActionMatcher(r.selector == null ? null : r.selector.actions);
                String dir = r.selector == null ? null : r.selector.direction;
                compiled.add(new RulePlan(r.id, r.expiresAt, dir, nm, am, r.effect));
            }
        }
        plan.set(List.copyOf(compiled));
        if (log.isDebugEnabled()) log.debug("CHAOS compiled {} rules", compiled.size());
    }

    private static NodeMatcher buildNodeMatcher(ChaosRule.NodeSel ns) {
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
                if (!roleNames.containsAll(roles)) return false;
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

    private static ActionMatcher buildActionMatcher(ChaosRule.ActionSel as) {
        if (as == null || as.allowGlobs == null || as.allowGlobs.isEmpty()) return a -> true;
        final List<Pattern> patterns = as.allowGlobs.stream().map(ChaosService::globToRegex).toList();
        return action -> {
            final String base = action.replaceAll("\\[.*\\]$", "");
            for (Pattern p : patterns) if (p.matcher(action).matches() || p.matcher(base).matches()) return true;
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
                case '[': case ']': case '\\': sb.append('\\').append(c); break;
                default: sb.append(c);
            }
        }
        sb.append('$'); return Pattern.compile(sb.toString());
    }

    /** Result of evaluating rules for an outbound send */
    public static final class Decision {
        public final boolean block, drop;
        public final long latencyMs;
        Decision(boolean block, boolean drop, long latencyMs) { this.block=block; this.drop=drop; this.latencyMs=latencyMs; }
    }

    /** Compose rules: BLOCK > DROP > (sum latency). Direction: only OUTBOUND enforced today. */
    public Decision decide(String action, DiscoveryNode target, long nowMs) {
        long latency = 0;
        boolean drop = false, block = false;

        for (RulePlan rp : plan.get()) {
            if (nowMs >= rp.expiresAt) continue;
            if (rp.direction != null && rp.direction.equals("inbound")) continue; // TODO inbound later
            if (!rp.nodeMatcher.test(target))  continue;
            if (!rp.actionMatcher.test(action)) continue;

            switch (rp.effect.type) {
                case BLOCK -> block = true;
                case DROP  -> drop  = true;
                case LATENCY -> latency += rp.effect.latency.delayMs; // jitter/sample (TODO)
            }
            if (block) break; // highest precedence
        }
        if (block) return new Decision(true, false, 0);
        if (drop)  return new Decision(false, true, 0);
        return new Decision(false, false, latency);
    }

    /** Called by node action for /_chaos/force_stop */
    public void suppressRules(java.util.Collection<String> ids) {
        suppressed.addAll(ids);
        if (log.isDebugEnabled()) log.debug("CHAOS force-stop suppressed {} rules (until next cluster-state)", ids.size());
    }
}
