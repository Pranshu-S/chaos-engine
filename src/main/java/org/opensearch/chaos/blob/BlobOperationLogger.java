package org.opensearch.chaos.blob;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.opensearch.common.unit.TimeValue;
import org.opensearch.threadpool.Scheduler;
import org.opensearch.threadpool.ThreadPool;

import java.util.DoubleSummaryStatistics;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

public class BlobOperationLogger {

    private static final Logger logger = LogManager.getLogger(BlobOperationLogger.class);

    private final Map<String, List<Long>> timings = new ConcurrentHashMap<>();
    private final Scheduler.Cancellable reportTask;

    public BlobOperationLogger(ThreadPool threadPool, long reportIntervalSeconds) {
        this.reportTask = threadPool.scheduleWithFixedDelay(
                this::logReport,
                TimeValue.timeValueSeconds(reportIntervalSeconds),
                ThreadPool.Names.GENERIC
        );
    }

    public void record(String blobName, String operation, boolean chaosInjected, long durationMs) {
        String blobType = classifyBlob(blobName);
        String key = blobType + "|" + operation + "|" + chaosInjected;
        timings.computeIfAbsent(key, k -> new CopyOnWriteArrayList<>()).add(durationMs);

        logger.debug("Blob op: type={}, op={}, chaos={}, blob={}, duration={}ms",
                blobType, operation, chaosInjected, blobName, durationMs);
    }

    static String classifyBlob(String blobName) {
        if (blobName == null) return "other";
        String lower = blobName.toLowerCase();
        if (lower.contains("manifest")) return "manifest";
        if (lower.contains("routing_table") || lower.contains("index_routing")) return "routing_table";
        if (lower.contains("metadata") || lower.contains("global_metadata") || lower.contains("index_metadata")) return "metadata";
        if (lower.contains("translog")) return "translog";
        if (lower.contains("segments")) return "segments";
        return "other";
    }

    private void logReport() {
        if (timings.isEmpty()) return;

        logger.info("== Blob Operation Timing Distribution ==");
        timings.forEach((key, durations) -> {
            if (durations.isEmpty()) return;
            String[] parts = key.split("\\|");
            String blobType = parts[0];
            String operation = parts[1];
            String chaos = parts[2];

            DoubleSummaryStatistics stats = durations.stream().mapToDouble(Long::doubleValue).summaryStatistics();

            List<Long> sorted = durations.stream().sorted().toList();
            long p50 = sorted.get(sorted.size() / 2);
            long p99 = sorted.get((int) (sorted.size() * 0.99));

            logger.info("  [{}] op={}, chaos={}: count={}, min={}ms, avg={}ms, p50={}ms, p99={}ms, max={}ms",
                    blobType, operation, chaos,
                    stats.getCount(),
                    (long) stats.getMin(),
                    String.format("%.1f", stats.getAverage()),
                    p50, p99,
                    (long) stats.getMax());
        });
        logger.info("=== End Blob Operation Timing Distribution ===");

        timings.clear();
    }

    public void close() {
        if (reportTask != null) {
            reportTask.cancel();
        }
        logReport();
    }
}
