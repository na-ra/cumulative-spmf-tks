package com.cumulativespmftks.experiment;

import java.nio.file.Path;

/**
 * Progress callbacks fired by {@link ExperimentRunner}. All methods are invoked
 * synchronously on whichever thread called {@code runNextChunk()}/{@code runAll()};
 * implementations that update a Swing UI must hop back to the Event Dispatch Thread
 * themselves (see project spec section 13).
 */
public interface ExperimentListener {

    ExperimentListener NO_OP = new ExperimentListener() {
    };

    default void onExperimentStateChanged(ExperimentState newState) {
    }

    default void onChunkStarted(int chunkIndex, int totalChunks, Path chunkFile) {
    }

    default void onChunkCompleted(ChunkOutcome outcome) {
    }

    /** Free-form progress/diagnostic text intended for the scrollable log area / experiment.log. */
    default void onLogMessage(String message) {
    }
}
