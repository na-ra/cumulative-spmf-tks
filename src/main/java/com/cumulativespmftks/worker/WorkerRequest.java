package com.cumulativespmftks.worker;

/**
 * Everything a fresh worker JVM needs to run a single TKS execution.
 *
 * <p>Optional TKS parameters are boxed types left {@code null} when not supplied,
 * so the worker only calls the corresponding {@code AlgoTKS} setter when the caller
 * explicitly asked for it - preserving SPMF's original default behavior otherwise
 * (see project spec section 10).
 */
public record WorkerRequest(
        String inputPath,
        String outputPath,
        int k,
        Integer minimumPatternLength,
        Integer maximumPatternLength,
        Integer maxGap,
        Boolean showSequenceIdentifiers) {

    public WorkerRequest(String inputPath, String outputPath, int k) {
        this(inputPath, outputPath, k, null, null, null, null);
    }
}
