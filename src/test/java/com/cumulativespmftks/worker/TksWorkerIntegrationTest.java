package com.cumulativespmftks.worker;

import com.cumulativespmftks.cumulative.CumulativeDatabase;
import com.cumulativespmftks.validation.PreflightValidator;
import com.cumulativespmftks.validation.PreflightValidator.PreflightResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * End-to-end integration test: runs the real supplied {@code AlgoTKS} implementation
 * in a fresh worker JVM against the tiny sample dataset.
 *
 * <p>Per project spec section 17, this test is skipped with a clear reason - rather
 * than silently passing or failing - when the supplied jar is absent or the current
 * JVM is not Java-version-compatible with it.
 */
class TksWorkerIntegrationTest {

    private static final Path SUPPLIED_JAR_PATH = Path.of("libs", "spmf.jar");
    private static final Path SAMPLE_CHUNK_1 = Path.of("sample-data", "chunks", "chunk_1.txt");
    private static final Path SAMPLE_CHUNK_2 = Path.of("sample-data", "chunks", "chunk_2.txt");

    @Test
    void runAlgorithmInFreshWorkerProcess_producesSuccessfulStructuredMetricsAndOutputFile(@TempDir Path tempDir)
            throws Exception {
        assumeCompatibleEnvironment();

        Path cumulativeFile = tempDir.resolve("cumulative.spmf");
        CumulativeDatabase database = new CumulativeDatabase(cumulativeFile);
        database.initialize();
        database.appendChunk(SAMPLE_CHUNK_1);
        database.appendChunk(SAMPLE_CHUNK_2);

        Path outputFile = tempDir.resolve("tks_output.txt");
        WorkerRequest request = new WorkerRequest(
                cumulativeFile.toAbsolutePath().toString(), outputFile.toAbsolutePath().toString(), 2);
        WorkerLaunchConfig config = WorkerLaunchConfig.defaultForCurrentJvm(SUPPLIED_JAR_PATH, List.of("-Xmx256m"));

        WorkerProcessResult result = new WorkerProcessRunner().run(request, config, tempDir);

        assertTrue(result.isSuccessful(),
                () -> "Worker failed. exitCode=" + result.exitCode() + " stderr=" + result.stderrLines()
                        + " stdout=" + result.stdoutLines());
        assertEquals(0, result.exitCode());
        assertNotNull(result.metrics());
        assertEquals(WorkerMetrics.Status.SUCCESS, result.metrics().status());
        assertTrue(result.metrics().patternCount() > 0, "expected at least one Top-K pattern");
        assertTrue(result.metrics().peakMemoryMb() >= 0);
        assertTrue(result.metrics().tksExecutionTimeMillis() >= 0);
        assertTrue(result.wallClockTimeMillis() >= result.metrics().tksExecutionTimeMillis(),
                "wall-clock time (includes JVM startup) must be at least the pure TKS execution time");

        assertTrue(Files.isRegularFile(outputFile), "TKS must write its Top-K output to the requested path");
        assertTrue(Files.size(outputFile) > 0);
    }

    @Test
    void workerReportsStructuredFailureRatherThanCrashing_whenInputPathDoesNotExist(@TempDir Path tempDir)
            throws Exception {
        assumeCompatibleEnvironment();

        Path missingInput = tempDir.resolve("does-not-exist.spmf");
        Path outputFile = tempDir.resolve("tks_output.txt");
        WorkerRequest request = new WorkerRequest(
                missingInput.toAbsolutePath().toString(), outputFile.toAbsolutePath().toString(), 2);
        WorkerLaunchConfig config = WorkerLaunchConfig.defaultForCurrentJvm(SUPPLIED_JAR_PATH, List.of("-Xmx256m"));

        WorkerProcessResult result = new WorkerProcessRunner().run(request, config, tempDir);

        assertTrue(result.exitCode() != 0);
        assertNotNull(result.metrics());
        assertEquals(WorkerMetrics.Status.FAILURE, result.metrics().status());
        assertNotNull(result.metrics().errorMessage());
    }

    private static void assumeCompatibleEnvironment() {
        PreflightResult preflight = new PreflightValidator().validate(SUPPLIED_JAR_PATH);
        assumeTrue(preflight.jarExists(), "Skipping: " + SUPPLIED_JAR_PATH + " is not present in this checkout.");
        assumeTrue(preflight.javaRuntimeCompatible(),
                "Skipping: current JVM (Java " + preflight.runtimeInfo().javaFeatureVersion()
                        + ") is not compatible with the supplied jar (requires Java "
                        + preflight.requiredJavaFeatureVersion() + "+).");
    }
}
