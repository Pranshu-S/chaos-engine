/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.trace;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class SvgGenerator {

    public static String generateSvg(List<TraceSpan> spans) {
        if (spans.isEmpty()) {
            return "<svg><text x='10' y='20'>No traces found</text></svg>";
        }

        // Get unique nodes
        Set<String> nodeSet = new HashSet<>();
        spans.forEach(
                s -> {
                    nodeSet.add(s.srcNodeName);
                    nodeSet.add(s.dstNodeName);
                });
        List<String> nodes = new ArrayList<>(nodeSet);
        Collections.sort(nodes);

        int nodeSpacing = 200;
        int width = 100 + nodes.size() * nodeSpacing;
        int height = 100 + spans.size() * 30 + 100;

        StringBuilder svg = new StringBuilder();
        svg.append("<svg xmlns='http://www.w3.org/2000/svg' width='")
                .append(width)
                .append("' height='")
                .append(height)
                .append("'>\n");

        // Add styles
        svg.append("<style>\n");
        svg.append("  .node { font: 14px sans-serif; fill: #333; }\n");
        svg.append("  .lifeline { stroke: #ccc; stroke-width: 2; stroke-dasharray: 5,5; }\n");
        svg.append(
                "  .arrow { stroke: #666; stroke-width: 2; fill: none; marker-end: url(#arrowhead);"
                        + " }\n");
        svg.append("  .success { stroke: #4a90e2; }\n");
        svg.append("  .error { stroke: #e24a4a; }\n");
        svg.append("  .label { font: 11px sans-serif; fill: #666; }\n");
        svg.append("</style>\n");

        // Add arrow marker
        svg.append("<defs>\n");
        svg.append(
                "  <marker id='arrowhead' markerWidth='10' markerHeight='7' refX='9' refY='3.5'"
                        + " orient='auto'>\n");
        svg.append("    <polygon points='0 0, 10 3.5, 0 7' fill='#666' />\n");
        svg.append("  </marker>\n");
        svg.append("</defs>\n");

        // Draw node headers and lifelines
        for (int i = 0; i < nodes.size(); i++) {
            int x = 50 + i * nodeSpacing;
            svg.append("<text class='node' x='")
                    .append(x)
                    .append("' y='30' text-anchor='middle'>")
                    .append(nodes.get(i))
                    .append("</text>\n");
            svg.append("<line class='lifeline' x1='")
                    .append(x)
                    .append("' y1='40' x2='")
                    .append(x)
                    .append("' y2='")
                    .append(height - 50)
                    .append("'/>\n");
        }

        // Draw traces
        for (int i = 0; i < spans.size(); i++) {
            TraceSpan span = spans.get(i);
            int srcIndex = nodes.indexOf(span.srcNodeName);
            int dstIndex = nodes.indexOf(span.dstNodeName);

            if (srcIndex == -1 || dstIndex == -1) continue;

            int srcX = 50 + srcIndex * nodeSpacing;
            int dstX = 50 + dstIndex * nodeSpacing;
            int y = 60 + i * 30;

            String cssClass = span.success ? "arrow success" : "arrow error";

            // Draw arrow
            svg.append("<line class='")
                    .append(cssClass)
                    .append("' x1='")
                    .append(srcX)
                    .append("' y1='")
                    .append(y)
                    .append("' x2='")
                    .append(dstX)
                    .append("' y2='")
                    .append(y)
                    .append("'/>\n");

            // Add label
            int labelX = (srcX + dstX) / 2;
            String label = getShortAction(span.action) + " (" + span.durationMs + "ms)";
            svg.append("<text class='label' x='")
                    .append(labelX)
                    .append("' y='")
                    .append(y - 5)
                    .append("' text-anchor='middle'>")
                    .append(label)
                    .append("</text>\n");
        }

        svg.append("</svg>");
        return svg.toString();
    }

    private static String getShortAction(String action) {
        if (action.contains("indices:data")) {
            String[] parts = action.split("/");
            return parts.length > 0 ? parts[parts.length - 1] : "data";
        }
        if (action.contains("cluster:")) {
            String[] parts = action.split("/");
            return parts.length > 0 ? parts[parts.length - 1] : "cluster";
        }
        return action.length() > 20 ? action.substring(action.lastIndexOf(':') + 1) : action;
    }
}
