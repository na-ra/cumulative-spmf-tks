package com.cumulativespmftks.experiment;

import java.nio.file.Path;

/**
 * Experiment-level totals for display in the UI / export (project spec section 11
 * and 13). Peak memory is intentionally the maximum observed across chunks, never a
 * sum - summing per-chunk peak-memory readings would not be a meaningful metric.
 */
public record ExperimentSummary(
        int totalChunksProcessed,
        long cumulativeSequenceCount,
        long totalTksExecutionTimeMillis,
        long totalExperimentWallTimeMillis,
        double maxPeakMemoryMb,
        Path outputDirectory,
        ExperimentState state) {
}
