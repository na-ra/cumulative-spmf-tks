package com.cumulativespmftks.qa;

import com.cumulativespmftks.cumulative.RunDirectory;
import com.cumulativespmftks.experiment.ExperimentConfig;
import com.cumulativespmftks.experiment.ExperimentListener;
import com.cumulativespmftks.experiment.ExperimentRunner;
import com.cumulativespmftks.experiment.ExperimentState;
import com.cumulativespmftks.experiment.TksParameters;
import com.cumulativespmftks.validation.PreflightValidator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Phase 8 acceptance check: one small complete experiment on {@code sample-data/chunks}
 * with the real supplied {@code AlgoTKS}, asserting every required on-disk artifact.
 * Skips when the jar is missing or Java-incompatible.
 */
class Phase8SampleExperiment {

    @Test
    void runSmallCompleteExperiment_producesAllRequiredArtifacts(@TempDir Path tempDir) throws Exception {
        Path jar = Path.of("libs", "spmf.jar");
        var preflight = new PreflightValidator().validate(jar);
        assumeTrue(preflight.isSuccessful(), "Skipping Phase 8 sample experiment: preflight failed.");

        Path runsBase = tempDir.resolve("runs");
        ExperimentConfig config = new ExperimentConfig(jar,
                List.of(Path.of("sample-data", "chunks", "chunk_1.txt"),
                        Path.of("sample-data", "chunks", "chunk_2.txt")),
                runsBase, 2, TksParameters.DEFAULTS, List.of("-Xmx256m"));
        RunDirectory runDirectory = RunDirectory.createNew(runsBase);
        ExperimentRunner runner = new ExperimentRunner(config, runDirectory, ExperimentListener.NO_OP);

        runner.runAll();

        assertEquals(ExperimentState.COMPLETED, runner.state());
        assertTrue(Files.isRegularFile(runDirectory.cumulativeDatabaseFile()));
        assertTrue(Files.size(runDirectory.cumulativeDatabaseFile()) > 0);
        assertTrue(Files.isRegularFile(runDirectory.metricsCsvFile()));
        assertTrue(Files.isRegularFile(runDirectory.metricsJsonFile()));
        assertTrue(Files.isRegularFile(runDirectory.experimentConfigFile()));
        assertTrue(Files.isRegularFile(runDirectory.experimentLogFile()));
        assertTrue(Files.isRegularFile(runDirectory.outputFileForChunkIndex(1)));
        assertTrue(Files.isRegularFile(runDirectory.outputFileForChunkIndex(2)));
        assertEquals(3, Files.readAllLines(runDirectory.metricsCsvFile()).size());
        assertTrue(Files.readString(runDirectory.metricsJsonFile()).contains("COMPLETED"));
        assertEquals(6, runner.summary().cumulativeSequenceCount());
    }
}
