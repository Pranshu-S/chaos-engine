/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.settings;

import java.util.List;

import org.opensearch.common.settings.Setting;

/**
 * Central place to define all Chaos plugin settings.
 *
 * <p>Keeping settings in a dedicated class ensures they are easy to discover, maintain, and reuse
 * across different parts of the plugin.
 */
public final class ChaosSettings {

    /**
     * The default artificial latency (in milliseconds) to inject into transport requests for chaos
     * testing.
     *
     * <ul>
     *   <li>Default: 5 ms
     *   <li>Minimum: 0
     *   <li>Scope: Node-level setting
     * </ul>
     */
    public static final Setting<Long> CHAOS_LATENCY_MS =
            Setting.longSetting("chaos.latency_ms", 5L, 0L, Setting.Property.NodeScope);

    /** Returns all settings defined by the Chaos plugin. */
    public static List<Setting<?>> allSettings() {
        return List.of(CHAOS_LATENCY_MS);
    }
}
