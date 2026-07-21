package com.cumulativespmftks.experiment;

/**
 * Lifecycle states for one {@link ExperimentRunner}. See project spec sections 14-15
 * for the required Run Next Chunk / Run All / Cancel / Reset semantics that drive
 * these transitions.
 *
 * <pre>
 * READY --runNextChunk/runAll--&gt; RUNNING --(success, more chunks left)--&gt; PAUSED --...--&gt; COMPLETED
 *   |                                |--(success, last chunk)-------------------------------&gt; COMPLETED
 *   |                                |--(chunk failure)---------------------------------------&gt; FAILED
 *   |                                |--(cancelled mid-chunk)---------------------------------&gt; CANCELLED
 *   |--cancel()---------------------------------------------------------------------------&gt; CANCELLED
 * PAUSED --cancel()------------------------------------------------------------------------&gt; CANCELLED
 * </pre>
 */
public enum ExperimentState {
    /** Configured but no chunk has been processed yet. */
    READY,
    /** A chunk is actively being appended and/or run through TKS right now. */
    RUNNING,
    /** Idle between chunks; at least one chunk succeeded and more remain. */
    PAUSED,
    /** Every chunk was processed successfully. */
    COMPLETED,
    /** Cancelled by the user before completion. */
    CANCELLED,
    /** Stopped because a chunk failed (see project spec section 15: do not continue silently). */
    FAILED;

    public boolean isTerminal() {
        return this == COMPLETED || this == CANCELLED || this == FAILED;
    }

    public boolean canRun() {
        return this == READY || this == PAUSED;
    }
}
