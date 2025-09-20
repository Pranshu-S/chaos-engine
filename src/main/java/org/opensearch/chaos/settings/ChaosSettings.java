package org.opensearch.chaos.settings;

import org.opensearch.common.settings.Setting;

import java.util.List;

/**
 * Central place to define all Chaos plugin settings.
 *
 * <p>
 * Keeping settings in a dedicated class ensures they are easy to
 * discover, maintain, and reuse across different parts of the plugin.
 * </p>
 */
public final class ChaosSettings {

    /**
     * The default artificial latency (in milliseconds) to inject into
     * transport requests for chaos testing.
     *
     * <ul>
     *   <li>Default: 5 ms</li>
     *   <li>Minimum: 0</li>
     *   <li>Scope: Node-level setting</li>
     * </ul>
     */
    public static final Setting<Long> CHAOS_LATENCY_MS =
            Setting.longSetting("chaos.latency_ms", 5L, 0L, Setting.Property.NodeScope);

    /**
     * Returns all settings defined by the Chaos plugin.
     */
    public static List<Setting<?>> allSettings() {
        return List.of(
                CHAOS_LATENCY_MS
        );
    }
}
