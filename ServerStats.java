import java.util.HashMap;
import java.util.Map;

final class ServerStats {
    private long totalRequests;
    private long totalWaitNanos;
    private long completedWaitSamples;
    private final Map<String, Long> byWorker = new HashMap<>();

    synchronized void requestReceived() { totalRequests++; }

    synchronized void workerServed(String workerName) {
        byWorker.put(workerName, byWorker.getOrDefault(workerName, 0L) + 1);
    }

    synchronized void recordWait(long nanos) {
        totalWaitNanos += Math.max(0, nanos);
        completedWaitSamples++;
    }

    synchronized String snapshot(RequestQueue queue, FileCache cache) {
        double averageMs = completedWaitSamples == 0 ? 0.0 :
                (totalWaitNanos / 1_000_000.0) / completedWaitSamples;
        StringBuilder out = new StringBuilder();
        out.append("{\n");
        out.append("  \"totalRequests\": ").append(totalRequests).append(",\n");
        out.append("  \"requestsByWorker\": {");
        boolean first = true;
        for (Map.Entry<String, Long> entry : byWorker.entrySet()) {
            if (!first) out.append(",");
            out.append("\n    \"").append(entry.getKey()).append("\": ").append(entry.getValue());
            first = false;
        }
        if (!first) out.append("\n  ");
        out.append("},\n");
        out.append("  \"queueCurrentLength\": ").append(queue.currentSize()).append(",\n");
        out.append("  \"queueMaximumLength\": ").append(queue.maximumSize()).append(",\n");
        out.append("  \"averageQueueWaitMs\": ").append(String.format(java.util.Locale.US, "%.3f", averageMs)).append(",\n");
        out.append("  \"cacheHits\": ").append(cache.hits()).append(",\n");
        out.append("  \"cacheMisses\": ").append(cache.misses()).append(",\n");
        out.append("  \"cacheEvictions\": ").append(cache.evictions()).append("\n");
        out.append("}");
        return out.toString();
    }
}
