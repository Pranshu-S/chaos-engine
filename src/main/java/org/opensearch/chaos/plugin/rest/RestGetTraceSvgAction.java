// src/main/java/org/opensearch/chaos/plugin/rest/RestGetTraceSvgAction.java
package org.opensearch.chaos.plugin.rest;

import org.opensearch.core.action.ActionListener;
import org.opensearch.client.node.NodeClient;
import org.opensearch.core.common.bytes.BytesArray;
import org.opensearch.core.rest.RestStatus;
import org.opensearch.rest.BaseRestHandler;
import org.opensearch.rest.BytesRestResponse;
import org.opensearch.rest.RestRequest;
import org.opensearch.rest.RestResponse;
import org.opensearch.chaos.plugin.trace.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class RestGetTraceSvgAction extends BaseRestHandler {
    @Override public String getName() { return "chaos_get_trace_svg"; }
    @Override public List<Route> routes() {
        return List.of(new Route(RestRequest.Method.GET, "/_chaos/trace/svg"));
    }

    @Override
    protected RestChannelConsumer prepareRequest(RestRequest req, NodeClient client) throws IOException {
        long windowMs = req.paramAsLong("window_ms", 10_000);
        int limit     = req.paramAsInt("limit", 2000);
        String style  = req.param("style", "sequence");      // "sequence" (new) or "timeline"
        String actions    = req.param("actions");
        String direction  = req.param("direction");
        String node       = req.param("node");

        // Rendering knobs (all optional)
        double pxPerMs = 0.18; // default scale: ms -> px (time goes downward)
        String ppm = req.param("px_per_ms");
        if (ppm != null) try { pxPerMs = Double.parseDouble(ppm); } catch (Exception ignore) {}

        Integer tickMs = null;
        if (req.hasParam("tick_ms")) tickMs = req.paramAsInt("tick_ms", 1000);
        boolean grid    = req.paramAsBoolean("grid", true);
        boolean labels  = req.paramAsBoolean("labels", true);
        boolean legend  = req.paramAsBoolean("legend", true);

        FetchTracesRequest r = new FetchTracesRequest();
        r.windowMs   = windowMs;
        r.limit      = limit;
        r.actionGlob = actions;
        r.direction  = direction;
        r.nodeFilter = node;

        final double scaleArg = pxPerMs;
        final Integer tickArg = tickMs;
        final boolean gridArg = grid, labelsArg = labels, legendArg = legend;
        final String styleArg = style;

        return ch -> client.execute(FetchTracesAction.INSTANCE, r, new ActionListener<FetchTracesNodesResponse>() {
            @Override public void onResponse(FetchTracesNodesResponse resp) {
                String svg = SvgBuilder.render(resp, styleArg, windowMs, scaleArg, tickArg, gridArg, labelsArg, legendArg);
                BytesRestResponse out = new BytesRestResponse(
                        RestStatus.OK, "image/svg+xml; charset=utf-8",
                        new BytesArray(svg.getBytes(StandardCharsets.UTF_8)));
                out.addHeader("Content-Encoding", "identity");
                ch.sendResponse(out);
            }
            @Override public void onFailure(Exception e) {
                try { ch.sendResponse(new BytesRestResponse(ch, e)); } catch (Exception ignore) {}
            }
        });
    }

    /* =======================  NEW RENDERER  ======================= */

    static final class SvgBuilder {
        static String esc(String s){ return (s==null)?"":s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;"); }

        static String render(FetchTracesNodesResponse resp,
                             String style, long windowMs,
                             double pxPerMs, Integer tickMs,
                             boolean grid, boolean labels, boolean legend) {

            java.util.List<TraceSpan> all = new java.util.ArrayList<>();
            for (var nr : resp.getNodes()) all.addAll(nr.spans);
            if (all.isEmpty()) {
                return "<svg xmlns='http://www.w3.org/2000/svg' width='600' height='40'>"
                        + "<text x='10' y='25' style='font:12px sans-serif'>no spans</text></svg>";
            }
            all.sort(java.util.Comparator.comparingLong(s -> s.startMs));

            if (!"timeline".equalsIgnoreCase(style)) {
                return renderSequence(all, windowMs, pxPerMs, tickMs, grid, labels, legend);
            } else {
                return renderTimeline(all, windowMs, pxPerMs, grid);
            }
        }

        static String renderSequence(java.util.List<TraceSpan> spans,
                                     long windowMs, double pxPerMs, Integer tickMs,
                                     boolean grid, boolean labels, boolean legend) {

            // Participants in appearance order (src/dst as seen in spans)
            java.util.LinkedHashSet<String> parts = new java.util.LinkedHashSet<>();
            for (TraceSpan s : spans) { parts.add(s.srcName); parts.add(s.dstName); }
            java.util.List<String> lanes = new java.util.ArrayList<>(parts);

            // Time window
            long t0 = spans.stream().mapToLong(s -> s.startMs).min().orElse(System.currentTimeMillis());
            long t1 = t0 + windowMs;

            // Ticks: prefer user value; else pick a nice round step
            int tick;
            if (tickMs != null && tickMs > 0) {
                tick = tickMs;
            } else if (windowMs <= 3000) {
                tick = 100;     // 100ms for tiny windows
            } else if (windowMs <= 15000) {
                tick = 500;     // 500ms for medium
            } else {
                tick = 1000;    // 1s
            }

            // Geometry
            int top = 56, left = 110, right = 20, bottom = 44;
            int colGap = 200;                        // participant spacing
            int width  = left + right + Math.max(0, (lanes.size() - 1)) * colGap;
            int height = (int)Math.max(top + bottom + 140, top + bottom + Math.ceil(windowMs * pxPerMs));

            // X for each participant
            java.util.Map<String,Integer> X = new java.util.LinkedHashMap<>();
            for (int i = 0; i < lanes.size(); i++) X.put(lanes.get(i), left + i * colGap);

            StringBuilder sb = new StringBuilder(128_000);
            sb.append("<svg xmlns='http://www.w3.org/2000/svg' width='").append(width)
                    .append("' height='").append(height).append("'>\n");

            sb.append("""
<defs>
  <marker id='arrow-solid' viewBox='0 0 10 10' refX='10' refY='5' markerWidth='6' markerHeight='6' orient='auto'>
    <path d='M 0 0 L 10 5 L 0 10 z' fill='#111'/>
  </marker>
  <marker id='arrow-ok' viewBox='0 0 10 10' refX='10' refY='5' markerWidth='6' markerHeight='6' orient='auto'>
    <path d='M 0 0 L 10 5 L 0 10 z' fill='#4a90e2'/>
  </marker>
  <marker id='arrow-err' viewBox='0 0 10 10' refX='10' refY='5' markerWidth='6' markerHeight='6' orient='auto'>
    <path d='M 0 0 L 10 5 L 0 10 z' fill='#e24a4a'/>
  </marker>
</defs>
<style>
  .lab{font:12px sans-serif; fill:#222}
  .tick{font:10px sans-serif; fill:#666}
  .lifeline{stroke:#bbb; stroke-width:1; stroke-dasharray:4 3}
  .grid{stroke:#eee; stroke-width:1}
  .msg{stroke:#111; stroke-width:1.3; fill:none}
  .respOK{stroke:#4a90e2; stroke-width:1.3; fill:none; stroke-dasharray:5 4}
  .respERR{stroke:#e24a4a; stroke-width:1.3; fill:none; stroke-dasharray:5 4}
  .actOK{fill:#4a90e233}
  .actERR{fill:#e24a4a33}
  .tag{font:11px sans-serif; fill:#111}
  .tagbg{fill:#fff; stroke:#ddd; stroke-width:.8; rx='3'}
  .legend{font:11px sans-serif; fill:#333}
</style>
""");

            // Grid + tick labels on the left margin
            if (grid) {
                long start = ((t0 + tick - 1) / tick) * tick; // snap up
                for (long t = start; t <= t1; t += tick) {
                    int y = (int)(top + (t - t0) * pxPerMs);
                    sb.append("<line class='grid' x1='").append(left - 70).append("' y1='").append(y)
                            .append("' x2='").append(width - 10).append("' y2='").append(y).append("'/>\n");
                    sb.append("<text class='tick' x='").append(left - 75).append("' y='").append(y - 2)
                            .append("' text-anchor='end'>").append(t - t0).append("ms</text>\n");
                }
            }

            // Participants + lifelines
            for (String p : lanes) {
                int x = X.get(p);
                sb.append("<text class='lab' x='").append(x).append("' y='20' text-anchor='middle'>")
                        .append(esc(p)).append("</text>\n");
                sb.append("<line class='lifeline' x1='").append(x).append("' y1='28' x2='").append(x)
                        .append("' y2='").append(height - bottom).append("'/>\n");
            }

            // --- replace your "for (TraceSpan s : spans) { ... }" body with this ---
            for (TraceSpan s : spans) {
                int x1 = X.get(s.srcName), x2 = X.get(s.dstName);
                double yReq  = top + Math.max(0, (s.startMs - t0) * pxPerMs);
                double yResp = yReq + Math.max(2, s.durationMs * pxPerMs);

                // Activation (dest)
                int actX = x2 - 5;
                int actH = (int)Math.max(2, yResp - yReq);
                sb.append("<rect x='").append(actX).append("' y='").append((int)yReq)
                        .append("' width='10' height='").append(actH).append("' class='")
                        .append(s.success ? "actOK" : "actERR").append("'/>\n");

                // ---- Request arrow: solid src -> dst ----
                sb.append("<line class='msg' x1='").append(x1).append("' y1='").append((int)yReq)
                        .append("' x2='").append(x2).append("' y2='").append((int)yReq)
                        .append("' marker-end='url(#arrow-solid)'/>\n");

                // ---- Response arrow: dashed dst -> src ----
                String cls  = s.success ? "respOK" : "respERR";
                String mark = s.success ? "url(#arrow-ok)" : "url(#arrow-err)";
                sb.append("<line class='").append(cls).append("' x1='").append(x2).append("' y1='")
                        .append((int)yResp).append("' x2='").append(x1).append("' y2='").append((int)yResp)
                        .append("' marker-end='").append(mark).append("'/>\n");

                if (labels) {
                    // ---- Request label (action) centered above request line ----
                    String reqText = shortAction(s.action);             // e.g. "search", "bulk"
                    int reqMidX = (x1 + x2) / 2;
                    int reqY    = (int)Math.max(14, yReq - 6);
                    int reqW    = Math.min(200, Math.max(40, reqText.length() * 6)); // crude width estimate
                    int reqH    = 16;

                    sb.append("<rect class='tagbg' x='").append(reqMidX - reqW/2).append("' y='")
                            .append(reqY - reqH + 4).append("' width='").append(reqW).append("' height='")
                            .append(reqH).append("' rx='3'/>");
                    sb.append("<text class='tagReq' x='").append(reqMidX).append("' y='").append(reqY)
                            .append("' text-anchor='middle'>").append(esc(reqText)).append("</text>\n");

                    // ---- Response label (action + latency + status) below response line ----
                    String respText = shortAction(s.action) + " • " + s.durationMs + "ms"
                            + (s.success ? "" : " • " + (s.error == null ? "error" : s.error));
                    int respMidX = (x1 + x2) / 2;
                    int respY    = (int)(yResp + 14);
                    int respW    = Math.min(240, Math.max(50, respText.length() * 6));
                    int respH    = 16;

                    sb.append("<rect class='tagbg' x='").append(respMidX - respW/2).append("' y='")
                            .append(respY - respH + 4).append("' width='").append(respW).append("' height='")
                            .append(respH).append("' rx='3'/>");
                    sb.append("<text class='tagResp' x='").append(respMidX).append("' y='").append(respY)
                            .append("' text-anchor='middle'>").append(esc(respText)).append("</text>\n");
                }
            }


            // Legend (optional)
            if (legend) {
                int lx = width - 200, ly = 18;
                sb.append("<g class='legend'>")
                        .append("<rect x='").append(lx - 12).append("' y='").append(ly - 14)
                        .append("' width='190' height='54' fill='#fff' stroke='#ddd'/>")
                        .append("<line x1='").append(lx).append("' y1='").append(ly).append("' x2='").append(lx+32)
                        .append("' y2='").append(ly).append("' class='msg' marker-end='url(#arrow-solid)'/>")
                        .append("<text x='").append(lx+40).append("' y='").append(ly+3).append("'>request</text>")
                        .append("<line x1='").append(lx).append("' y1='").append(ly+18).append("' x2='").append(lx+32)
                        .append("' y2='").append(ly+18).append("' class='respOK' marker-end='url(#arrow-ok)'/>")
                        .append("<text x='").append(lx+40).append("' y='").append(ly+21).append("'>response (ok)</text>")
                        .append("<line x1='").append(lx).append("' y1='").append(ly+36).append("' x2='").append(lx+32)
                        .append("' y2='").append(ly+36).append("' class='respERR' marker-end='url(#arrow-err)'/>")
                        .append("<text x='").append(lx+40).append("' y='").append(ly+39).append("'>response (error)</text>")
                        .append("</g>");
            }

            sb.append("</svg>");
            return sb.toString();
        }

        /** Keep the old left→right timeline as a fallback (unchanged except paramized scale+grid). */
        static String renderTimeline(java.util.List<TraceSpan> spans, long windowMs, double pxPerMs, boolean grid) {
            long t0 = spans.stream().mapToLong(s -> s.startMs).min().orElse(System.currentTimeMillis());
            int laneH = 20;
            java.util.LinkedHashMap<String,Integer> lane = new java.util.LinkedHashMap<>();
            java.util.List<String> names = new java.util.ArrayList<>();
            for (TraceSpan s : spans) {
                lane.computeIfAbsent(s.action, k -> { names.add(k); return names.size()-1; });
            }
            int width = (int)Math.min(Math.max(600, windowMs*pxPerMs + 140), 5000);
            int height = Math.max(60, names.size()*laneH + 40);

            StringBuilder sb = new StringBuilder(32_768);
            sb.append("<svg xmlns='http://www.w3.org/2000/svg' width='").append(width)
                    .append("' height='").append(height).append("'>")
                    .append("<style>.lab{font:12px sans-serif;fill:#222}.grid{stroke:#eee;stroke-width:1}</style>");

            if (grid) {
                int tick = (windowMs <= 6000L) ? 500 : 1000;
                for (long t = snapUp(t0, tick), end=t0+windowMs; t <= end; t += tick) {
                    int x = (int) (120 + (t - t0) * pxPerMs);
                    sb.append("<line class='grid' x1='").append(x).append("' y1='10' x2='").append(x).append("' y2='")
                            .append(height-10).append("'/>\n");
                }
            }

            for (int i=0;i<names.size();i++) {
                int y = 20 + i*laneH;
                sb.append("<text class='lab' x='8' y='").append(y).append("'>").append(esc(names.get(i))).append("</text>\n");
            }
            for (TraceSpan s : spans) {
                int y = 10 + lane.get(s.action)*laneH;
                double x = 120 + Math.max(0,(s.startMs - t0)) * pxPerMs;
                double w = Math.max(1, Math.min(windowMs*pxPerMs, s.durationMs * pxPerMs));
                String color = s.success ? "#4a90e2" : "#e24a4a";
                sb.append("<rect x='").append((int)x).append("' y='").append(y)
                        .append("' width='").append((int)w).append("' height='10' fill='").append(color).append("'/>");
            }
            sb.append("</svg>");
            return sb.toString();
        }

        private static long snapUp(long base, long step) {
            long r = base % step;
            return r == 0 ? base : (base + (step - r));
        }

        private static String shortAction(String a) {
            if (a == null) return "";
            int i = a.lastIndexOf('/');
            return (i >= 0 && i+1 < a.length()) ? a.substring(i+1) : a;
        }
    }
}
