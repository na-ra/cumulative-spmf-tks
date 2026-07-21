package com.cumulativespmftks.worker;

import java.util.List;

/**
 * Outcome of running one worker process, as observed by the parent.
 *
 * @param wallClockTimeMillis time from process start until it exited, including JVM
 *                            startup - distinct from {@link WorkerMetrics#tksExecutionTimeMillis()},
 *                            which only covers the {@code runAlgorithm(...)} call itself.
 */
public record WorkerProcessResult(
        int exitCode,
        WorkerMetrics metrics,
        List<String> stdoutLines,
        List<String> stderrLines,
        long wallClockTimeMillis) {

    public boolean isSuccessful() {
        return exitCode == 0 && metrics != null && metrics.status() == WorkerMetrics.Status.SUCCESS;
    }
}
