package com.cumulativespmftks.experiment;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExperimentStateTest {

    @Test
    void isTerminal_trueOnlyForCompletedCancelledAndFailed() {
        assertFalse(ExperimentState.READY.isTerminal());
        assertFalse(ExperimentState.RUNNING.isTerminal());
        assertFalse(ExperimentState.PAUSED.isTerminal());
        assertTrue(ExperimentState.COMPLETED.isTerminal());
        assertTrue(ExperimentState.CANCELLED.isTerminal());
        assertTrue(ExperimentState.FAILED.isTerminal());
    }

    @Test
    void canRun_trueOnlyForReadyAndPaused() {
        assertTrue(ExperimentState.READY.canRun());
        assertTrue(ExperimentState.PAUSED.canRun());
        assertFalse(ExperimentState.RUNNING.canRun());
        assertFalse(ExperimentState.COMPLETED.canRun());
        assertFalse(ExperimentState.CANCELLED.canRun());
        assertFalse(ExperimentState.FAILED.canRun());
    }
}
