package com.cumulativespmftks.worker;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Exercises the actual process-launch and stdout/stderr-capture machinery by
 * spawning a real worker JVM. Uses a deliberately invalid request (k=0) so the
 * worker fails before ever loading {@code AlgoTKS} - meaning this test does not
 * require the supplied SPMF jar to be present or Java-version-compatible.
 */
class WorkerProcessRunnerTest {

    @Test
    void run_launchesRealProcessAndCapturesStructuredFailureMetrics(@TempDir Path tempDir) throws Exception {
        WorkerRequest request = new WorkerRequest("in.spmf", "out.txt", 0);
        WorkerLaunchConfig config = WorkerLaunchConfig.defaultForCurrentJvm(Path.of("libs", "spmf.jar"), List.of());

        WorkerProcessResult result = new WorkerProcessRunner().run(request, config, tempDir);

        assertNotEquals(0, result.exitCode());
        assertFalse(result.isSuccessful());
        assertNotNull(result.metrics());
        assertEquals(WorkerMetrics.Status.FAILURE, result.metrics().status());
        assertNotNull(result.metrics().errorMessage());
        assertTrue(result.wallClockTimeMillis() >= 0);
        assertTrue(result.stdoutLines().stream().anyMatch(l -> l.startsWith(TksWorkerMain.METRICS_PREFIX)));
    }

    @Test
    void run_passesJvmArgumentsToWorkerProcess(@TempDir Path tempDir) throws Exception {
        WorkerRequest request = new WorkerRequest("in.spmf", "out.txt", 0);
        WorkerLaunchConfig config = WorkerLaunchConfig.defaultForCurrentJvm(Path.of("libs", "spmf.jar"), List.of("-Xmx64m"));

        // Merely verifies a custom JVM argument does not break process launch; the
        // worker still fails fast on k=0 regardless.
        WorkerProcessResult result = new WorkerProcessRunner().run(request, config, tempDir);

        assertNotEquals(0, result.exitCode());
        assertNotNull(result.metrics());
    }
}
