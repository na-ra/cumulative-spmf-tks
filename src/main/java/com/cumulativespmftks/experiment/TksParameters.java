package com.cumulativespmftks.experiment;

/**
 * Optional advanced TKS parameters (project spec section 10). Every field is boxed
 * and defaults to {@code null}, meaning "not specified" - the worker only calls the
 * corresponding {@code AlgoTKS} setter when a value is explicitly provided, so
 * SPMF's original default behavior is preserved otherwise.
 */
public record TksParameters(
        Integer minimumPatternLength,
        Integer maximumPatternLength,
        Integer maxGap,
        Boolean showSequenceIdentifiers) {

    public static final TksParameters DEFAULTS = new TksParameters(null, null, null, null);
}
