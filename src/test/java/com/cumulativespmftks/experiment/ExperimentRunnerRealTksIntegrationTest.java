package com.cumulativespmftks.experiment;

import com.cumulativespmftks.cumulative.RunDirectory;
import com.cumulativespmftks.validation.PreflightValidator;
import com.cumulativespmftks.validation.PreflightValidator.PreflightResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * End-to-end test of the full experiment pipeline (append -&gt; fresh worker JVM
 * -&gt; real {@code AlgoTKS}) across two cumulative stages.
 *
 * <p>Per project spec section 17, this is skipped with a clear reason - rather than
 * silently passing - when the supplied jar is absent or the current JVM is not
 * Java-version-compatible with it.
 */
class ExperimentRunnerRealTksIntegrationTest {

    private static final Path SUPPLIED_JAR_PATH = Path.of("libs", "spmf.jar");
    private static final Path CHUNK_1 = Path.of("sample-data", "chunks", "chunk_1.txt");
    private static final Path CHUNK_2 = Path.of("sample-data", "chunks", "chunk_2.txt");

    @Test
    void runAll_withRealTks_processesBothChunksAndProducesOneOutputFilePerChunk(@TempDir Path tempDir)
            throws Exception {
        PreflightResult preflight = new PreflightValidator().validate(SUPPLIED_JAR_PATH);
        assumeTrue(preflight.jarExists(), "Skipping: " + SUPPLIED_JAR_PATH + " is not present in this checkout.");
        assumeTrue(preflight.javaRuntimeCompatible(),
                "Skipping: current JVM (Java " + preflight.runtimeInfo().javaFeatureVersion()
                        + ") is not compatible with the supplied jar (requires Java "
                        + preflight.requiredJavaFeatureVersion() + "+).");

        ExperimentConfig config = new ExperimentConfig(SUPPLIED_JAR_PATH, List.of(CHUNK_1, CHUNK_2),
                tempDir.resolve("runs"), 2, TksParameters.DEFAULTS, List.of("-Xmx256m"));
        RunDirectory runDirectory = RunDirectory.createNew(tempDir.resolve("runs"));
        ExperimentRunner runner = new ExperimentRunner(config, runDirectory, ExperimentListener.NO_OP);

        List<ChunkOutcome> processed = runner.runAll();

        assertEquals(2, processed.size());
        assertEquals(ExperimentState.COMPLETED, runner.state());
        assertTrue(processed.stream().allMatch(o -> o.status() == ChunkOutcome.ChunkStatus.SUCCESS));

        ChunkOutcome first = processed.get(0);
        ChunkOutcome second = processed.get(1);
        assertEquals(3, first.newSequenceCount());
        assertEquals(3, first.cumulativeSequenceCount());
        assertEquals(3, second.newSequenceCount());
        assertEquals(6, second.cumulativeSequenceCount());
        assertTrue(first.tksExecutionTimeMillis() >= 0);
        assertTrue(second.workerWallClockTimeMillis() >= second.tksExecutionTimeMillis());

        Path firstOutput = runDirectory.outputFileForChunkIndex(1);
        Path secondOutput = runDirectory.outputFileForChunkIndex(2);
        assertNotEquals(firstOutput, secondOutput, "each chunk's TKS output must be saved to its own file");
        assertTrue(Files.isRegularFile(firstOutput));
        assertTrue(Files.isRegularFile(secondOutput));
        assertTrue(Files.size(firstOutput) > 0);
        assertTrue(Files.size(secondOutput) > 0);

        ExperimentSummary summary = runner.summary();
        assertEquals(2, summary.totalChunksProcessed());
        assertEquals(6, summary.cumulativeSequenceCount());
        assertTrue(summary.totalTksExecutionTimeMillis() >= 0);
        assertTrue(summary.maxPeakMemoryMb() >= 0);
        assertEquals(ExperimentState.COMPLETED, summary.state());
        assertEquals(runDirectory.root(), summary.outputDirectory());
    }
}
