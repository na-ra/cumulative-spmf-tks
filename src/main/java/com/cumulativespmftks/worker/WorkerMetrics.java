package com.cumulativespmftks.worker;

/**
 * The single structured metrics record a worker process prints to stdout, prefixed
 * with {@link TksWorkerMain#METRICS_PREFIX}, for the parent process to parse.
 *
 * <p>{@code peakMemoryMb} is SPMF's own self-reported estimate (see
 * {@code ca.pfv.spmf.tools.MemoryLogger}), not an OS-level RSS measurement - callers
 * must label it accordingly (project spec section 11).
 */
public record WorkerMetrics(
        Status status,
        long tksExecutionTimeMillis,
        double peakMemoryMb,
        int patternCount,
        String outputPath,
        String errorMessage) {

    public enum Status {
        SUCCESS, FAILURE
    }
}
