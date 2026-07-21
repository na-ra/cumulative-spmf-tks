package com.cumulativespmftks.experiment;

/**
 * Per-chunk result, covering every metric required by project spec section 11.
 *
 * @param chunkIndex               1-based position of this chunk in the experiment
 * @param chunkFileName            original chunk file name (not its full path)
 * @param newSequenceCount         sequences contributed by this chunk alone
 * @param cumulativeSequenceCount  total sequences in the cumulative database after this chunk
 * @param chunkSizeBytes           size of this chunk file in bytes
 * @param cumulativeSizeBytes      size of the cumulative database in bytes after this chunk
 * @param appendTimeMillis         time to append this chunk to the cumulative database
 * @param tksExecutionTimeMillis   time spent inside {@code AlgoTKS.runAlgorithm(...)} only
 * @param workerWallClockTimeMillis time from worker process start to exit, including JVM startup
 * @param endToEndTimeMillis       time from starting the append until metrics were received
 * @param peakMemoryMb             SPMF-reported peak heap memory estimate, not OS-level RSS
 * @param patternCount             number of Top-K patterns returned
 * @param outputFilePath           path to this chunk's saved TKS output file, or {@code null} if none was produced
 * @param status                   outcome of processing this chunk
 * @param errorMessage             concise failure/cancellation reason, or {@code null} on success
 */
public record ChunkOutcome(
        int chunkIndex,
        String chunkFileName,
        int newSequenceCount,
        long cumulativeSequenceCount,
        long chunkSizeBytes,
        long cumulativeSizeBytes,
        long appendTimeMillis,
        long tksExecutionTimeMillis,
        long workerWallClockTimeMillis,
        long endToEndTimeMillis,
        double peakMemoryMb,
        int patternCount,
        String outputFilePath,
        ChunkStatus status,
        String errorMessage) {

    public enum ChunkStatus {
        SUCCESS, FAILED, CANCELLED
    }
}
