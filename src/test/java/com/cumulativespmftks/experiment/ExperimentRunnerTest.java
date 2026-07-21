package com.cumulativespmftks.experiment;

import com.cumulativespmftks.cumulative.RunDirectory;
import com.cumulativespmftks.worker.WorkerLaunchConfig;
import com.cumulativespmftks.worker.WorkerMetrics;
import com.cumulativespmftks.worker.WorkerProcessResult;
import com.cumulativespmftks.worker.WorkerRequest;
import com.cumulativespmftks.worker.WorkerRunner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Exercises {@link ExperimentRunner}'s state machine, per-chunk/total metrics, and
 * cancellation logic using {@link ScriptedWorkerRunner} - a fake {@code WorkerRunner}
 * that never launches a real process - so these scenarios run fast and
 * deterministically without depending on the real SPMF jar being present.
 *
 * <p>{@link ExperimentRunnerRealTksIntegrationTest} separately covers the real
 * end-to-end path with the actual supplied jar.
 */
class ExperimentRunnerTest {

    private static final Path CHUNK_1 = Path.of("sample-data", "chunks", "chunk_1.txt");
    private static final Path CHUNK_2 = Path.of("sample-data", "chunks", "chunk_2.txt");
    private static final Path FAKE_JAR_PATH = Path.of("libs", "spmf.jar");

    @Test
    void runNextChunk_singleChunkExperiment_succeedsAndTransitionsToCompleted(@TempDir Path tempDir)
            throws IOException {
        ExperimentRunner runner = newRunner(tempDir, List.of(CHUNK_1),
                new ScriptedWorkerRunner(List.of(req -> ScriptedWorkerRunner.success(5, 42, 12.5, req.outputPath()))));

        ChunkOutcome outcome = runner.runNextChunk();

        assertEquals(ChunkOutcome.ChunkStatus.SUCCESS, outcome.status());
        assertEquals(1, outcome.chunkIndex());
        assertEquals(3, outcome.newSequenceCount());
        assertEquals(3, outcome.cumulativeSequenceCount());
        assertEquals(5, outcome.patternCount());
        assertEquals(42, outcome.tksExecutionTimeMillis());
        assertEquals(12.5, outcome.peakMemoryMb());
        assertEquals(ExperimentState.COMPLETED, runner.state());
        assertFalse(runner.hasMoreChunks());
    }

    @Test
    void runNextChunk_firstOfTwoChunks_transitionsToPausedNotCompleted(@TempDir Path tempDir) throws IOException {
        ExperimentRunner runner = newRunner(tempDir, List.of(CHUNK_1, CHUNK_2), new ScriptedWorkerRunner(List.of(
                req -> ScriptedWorkerRunner.success(1, 10, 1.0, req.outputPath()),
                req -> ScriptedWorkerRunner.success(2, 20, 2.0, req.outputPath()))));

        ChunkOutcome first = runner.runNextChunk();

        assertEquals(ExperimentState.PAUSED, runner.state());
        assertTrue(runner.hasMoreChunks());
        assertEquals(1, runner.outcomes().size());
        assertEquals(ChunkOutcome.ChunkStatus.SUCCESS, first.status());
    }

    @Test
    void runAll_twoChunks_bothSucceedAndCumulativeCountsAccumulate(@TempDir Path tempDir) throws IOException {
        ExperimentRunner runner = newRunner(tempDir, List.of(CHUNK_1, CHUNK_2), new ScriptedWorkerRunner(List.of(
                req -> ScriptedWorkerRunner.success(1, 10, 1.0, req.outputPath()),
                req -> ScriptedWorkerRunner.success(2, 20, 2.0, req.outputPath()))));

        List<ChunkOutcome> processed = runner.runAll();

        assertEquals(2, processed.size());
        assertEquals(ExperimentState.COMPLETED, runner.state());
        assertEquals(3, processed.get(0).cumulativeSequenceCount());
        assertEquals(6, processed.get(1).cumulativeSequenceCount());
        assertNotNull(processed.get(0).outputFilePath());
        assertNotNull(processed.get(1).outputFilePath());
    }

    @Test
    void summary_afterTwoSuccessfulChunks_computesMaxMemoryNotSumAndTotalTksTime(@TempDir Path tempDir)
            throws IOException {
        ExperimentRunner runner = newRunner(tempDir, List.of(CHUNK_1, CHUNK_2), new ScriptedWorkerRunner(List.of(
                req -> ScriptedWorkerRunner.success(1, 100, 30.0, req.outputPath()),
                req -> ScriptedWorkerRunner.success(2, 250, 45.0, req.outputPath()))));

        runner.runAll();
        ExperimentSummary summary = runner.summary();

        assertEquals(2, summary.totalChunksProcessed());
        assertEquals(6, summary.cumulativeSequenceCount());
        assertEquals(350, summary.totalTksExecutionTimeMillis());
        assertEquals(45.0, summary.maxPeakMemoryMb(), "peak memory must be the max across chunks, never a sum");
        assertEquals(ExperimentState.COMPLETED, summary.state());
        assertTrue(summary.totalExperimentWallTimeMillis() >= 0);
    }

    @Test
    void runAll_firstChunkFails_stopsImmediatelyAndDoesNotAttemptSecondChunk(@TempDir Path tempDir)
            throws IOException {
        ScriptedWorkerRunner scripted = new ScriptedWorkerRunner(
                List.of(req -> ScriptedWorkerRunner.failure("TKS threw an exception")));
        ExperimentRunner runner = newRunner(tempDir, List.of(CHUNK_1, CHUNK_2), scripted);

        List<ChunkOutcome> processed = runner.runAll();

        assertEquals(1, processed.size());
        assertEquals(ChunkOutcome.ChunkStatus.FAILED, processed.get(0).status());
        assertEquals("TKS threw an exception", processed.get(0).errorMessage());
        assertEquals(ExperimentState.FAILED, runner.state());
        assertFalse(runner.hasMoreChunks());
        assertEquals(1, scripted.callCount(), "the second chunk must never be attempted after a failure");
    }

    @Test
    void runNextChunk_afterExperimentAlreadyCompleted_throwsIllegalStateException(@TempDir Path tempDir)
            throws IOException {
        ExperimentRunner runner = newRunner(tempDir, List.of(CHUNK_1),
                new ScriptedWorkerRunner(List.of(req -> ScriptedWorkerRunner.success(1, 1, 1.0, req.outputPath()))));

        runner.runNextChunk();

        assertThrows(IllegalStateException.class, runner::runNextChunk);
    }

    @Test
    void cancel_beforeAnyChunkIsProcessed_transitionsImmediatelyToCancelled(@TempDir Path tempDir) throws IOException {
        ExperimentRunner runner = newRunner(tempDir, List.of(CHUNK_1),
                new ScriptedWorkerRunner(List.of(req -> ScriptedWorkerRunner.success(1, 1, 1.0, req.outputPath()))));

        runner.cancel();

        assertEquals(ExperimentState.CANCELLED, runner.state());
        assertThrows(IllegalStateException.class, runner::runNextChunk);
    }

    @Test
    void cancel_calledBetweenChunks_stopsRunAllBeforeRemainingChunks(@TempDir Path tempDir) throws IOException {
        ScriptedWorkerRunner scripted = new ScriptedWorkerRunner(List.of(
                req -> ScriptedWorkerRunner.success(1, 10, 1.0, req.outputPath()),
                req -> ScriptedWorkerRunner.success(2, 20, 2.0, req.outputPath())));

        AtomicReference<ExperimentRunner> runnerRef = new AtomicReference<>();
        ExperimentListener cancelAfterFirstChunk = new ExperimentListener() {
            @Override
            public void onChunkCompleted(ChunkOutcome outcome) {
                if (outcome.chunkIndex() == 1) {
                    runnerRef.get().cancel();
                }
            }
        };

        ExperimentRunner runner = newRunner(tempDir, List.of(CHUNK_1, CHUNK_2), scripted, cancelAfterFirstChunk);
        runnerRef.set(runner);

        List<ChunkOutcome> processed = runner.runAll();

        assertEquals(1, processed.size(), "cancellation between chunks must stop before the second chunk starts");
        assertEquals(ExperimentState.CANCELLED, runner.state());
        assertEquals(1, scripted.callCount());
    }

    @Test
    void runNextChunk_withMissingJar_realWorkerProcessReportsStructuredFailure(@TempDir Path tempDir)
            throws IOException {
        // Uses the real WorkerProcessRunner/WorkerLaunchConfig pipeline (unlike the scripted tests above),
        // but a deliberately nonexistent jar so AlgoTKS classloading fails predictably - this exercises the
        // full process-launch wiring without requiring the real supplied jar to be present.
        ExperimentConfig config = new ExperimentConfig(Path.of("libs", "definitely-does-not-exist.jar"),
                List.of(CHUNK_1, CHUNK_2), tempDir.resolve("runs"), 2, TksParameters.DEFAULTS, List.of());
        RunDirectory runDirectory = RunDirectory.createNew(tempDir.resolve("runs"));
        ExperimentRunner runner = new ExperimentRunner(config, runDirectory, ExperimentListener.NO_OP);

        ChunkOutcome outcome = runner.runNextChunk();

        assertEquals(ChunkOutcome.ChunkStatus.FAILED, outcome.status());
        assertNotNull(outcome.errorMessage());
        assertEquals(ExperimentState.FAILED, runner.state());
        assertFalse(runner.hasMoreChunks());
    }

    @Test
    void cancel_whileWorkerProcessIsActive_terminatesProcessAndReportsCancelledChunk(@TempDir Path tempDir)
            throws Exception {
        ExperimentConfig config = new ExperimentConfig(FAKE_JAR_PATH, List.of(CHUNK_1), tempDir.resolve("runs"), 2,
                TksParameters.DEFAULTS, List.of());
        RunDirectory runDirectory = RunDirectory.createNew(tempDir.resolve("runs"));
        WorkerLaunchConfig launchConfig = WorkerLaunchConfig.defaultForCurrentJvm(FAKE_JAR_PATH, List.of());
        ExperimentRunner runner = new ExperimentRunner(config, runDirectory, launchConfig,
                new SlowRealProcessWorkerRunner(), ExperimentListener.NO_OP);

        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<ChunkOutcome> future = executor.submit(runner::runNextChunk);

            // Give the simulated long-running worker process time to actually start before cancelling it.
            Thread.sleep(500);
            runner.cancel();

            ChunkOutcome outcome = future.get(15, TimeUnit.SECONDS);

            assertEquals(ChunkOutcome.ChunkStatus.CANCELLED, outcome.status());
            assertEquals(ExperimentState.CANCELLED, runner.state());
        } finally {
            executor.shutdownNow();
        }
    }

    private static ExperimentRunner newRunner(Path tempDir, List<Path> chunks, WorkerRunner workerRunner) {
        return newRunner(tempDir, chunks, workerRunner, ExperimentListener.NO_OP);
    }

    private static ExperimentRunner newRunner(Path tempDir, List<Path> chunks, WorkerRunner workerRunner,
            ExperimentListener listener) {
        ExperimentConfig config = new ExperimentConfig(FAKE_JAR_PATH, chunks, tempDir.resolve("runs"), 2,
                TksParameters.DEFAULTS, List.of());
        RunDirectory runDirectory;
        try {
            runDirectory = RunDirectory.createNew(tempDir.resolve("runs"));
        } catch (IOException e) {
            throw new UncheckedIoTestSetupException(e);
        }
        WorkerLaunchConfig launchConfig = WorkerLaunchConfig.defaultForCurrentJvm(FAKE_JAR_PATH, List.of());
        return new ExperimentRunner(config, runDirectory, launchConfig, workerRunner, listener);
    }

    private static final class UncheckedIoTestSetupException extends RuntimeException {
        UncheckedIoTestSetupException(IOException cause) {
            super(cause);
        }
    }

    /** Spawns a real, slow OS process so cancellation can be exercised against an actual killable {@link Process}. */
    private static final class SlowRealProcessWorkerRunner implements WorkerRunner {
        @Override
        public WorkerProcessResult run(WorkerRequest request, WorkerLaunchConfig config, Path workingDirectory,
                Consumer<Process> onProcessStarted) throws IOException, InterruptedException {
            ProcessBuilder builder = new ProcessBuilder("ping", "-n", "30", "127.0.0.1");
            builder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            builder.redirectError(ProcessBuilder.Redirect.DISCARD);
            Process process = builder.start();
            onProcessStarted.accept(process);

            int exitCode = process.waitFor();
            WorkerMetrics metrics = new WorkerMetrics(WorkerMetrics.Status.FAILURE, 0, 0.0, 0, null,
                    "Simulated slow worker exited with code " + exitCode);
            return new WorkerProcessResult(exitCode, metrics, List.of(), List.of(), 30_000);
        }
    }
}
