package com.cumulativespmftks.experiment;

import com.cumulativespmftks.cumulative.CumulativeDatabase;
import com.cumulativespmftks.cumulative.RunDirectory;
import com.cumulativespmftks.export.ExperimentArtifacts;
import com.cumulativespmftks.worker.WorkerLaunchConfig;
import com.cumulativespmftks.worker.WorkerMetrics;
import com.cumulativespmftks.worker.WorkerProcessResult;
import com.cumulativespmftks.worker.WorkerProcessRunner;
import com.cumulativespmftks.worker.WorkerRequest;
import com.cumulativespmftks.worker.WorkerRunner;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Drives one experiment end-to-end: for every chunk, in order, appends it to the
 * cumulative database on disk and then runs the full accumulated database through
 * TKS in a fresh worker JVM (project spec sections 8, 9, and 14).
 *
 * <p>Chunks are always processed strictly one at a time, in order - never in
 * parallel, since each stage depends on the cumulative file produced by the
 * previous one. The only method safe to call concurrently, from a different thread,
 * while {@link #runNextChunk()} or {@link #runAll()} is in progress is
 * {@link #cancel()}.
 *
 * <p>Also owns incremental export of {@code experiment-config.json},
 * {@code experiment.log}, {@code metrics.csv}, and {@code metrics.json} (sections
 * 12 and 16) so partial results survive a later failure.
 */
public final class ExperimentRunner {

    private final ExperimentConfig config;
    private final RunDirectory runDirectory;
    private final CumulativeDatabase cumulativeDatabase;
    private final WorkerLaunchConfig workerLaunchConfig;
    private final WorkerRunner workerRunner;
    private final ExperimentListener listener;
    private final ExperimentArtifacts artifacts;

    private final List<ChunkOutcome> outcomes = new CopyOnWriteArrayList<>();
    private final AtomicReference<Process> activeWorkerProcess = new AtomicReference<>();

    private volatile ExperimentState state = ExperimentState.READY;
    private volatile boolean cancelRequested = false;
    private volatile Instant experimentStartTime;
    private volatile Instant experimentEndTime;
    private boolean cumulativeInitialized = false;

    public ExperimentRunner(ExperimentConfig config, RunDirectory runDirectory, ExperimentListener listener) {
        this(config, runDirectory,
                WorkerLaunchConfig.defaultForCurrentJvm(config.jarPath(), config.jvmArguments()),
                new WorkerProcessRunner(), listener);
    }

    /** Package-visible so tests can inject a fake {@link WorkerRunner} without touching the real SPMF jar. */
    ExperimentRunner(ExperimentConfig config, RunDirectory runDirectory, WorkerLaunchConfig workerLaunchConfig,
            WorkerRunner workerRunner, ExperimentListener listener) {
        this.config = config;
        this.runDirectory = runDirectory;
        this.cumulativeDatabase = new CumulativeDatabase(runDirectory.cumulativeDatabaseFile());
        this.workerLaunchConfig = workerLaunchConfig;
        this.workerRunner = workerRunner;
        ExperimentListener delegate = listener != null ? listener : ExperimentListener.NO_OP;
        this.artifacts = new ExperimentArtifacts(runDirectory, warning -> delegate.onLogMessage("WARNING: " + warning));
        this.listener = wrappingListener(delegate);
        this.artifacts.initialize(config);
    }

    private ExperimentListener wrappingListener(ExperimentListener delegate) {
        return new ExperimentListener() {
            @Override
            public void onExperimentStateChanged(ExperimentState newState) {
                delegate.onExperimentStateChanged(newState);
            }

            @Override
            public void onChunkStarted(int chunkIndex, int totalChunks, Path chunkFile) {
                artifacts.appendLog("Starting chunk " + chunkIndex + "/" + totalChunks + ": " + chunkFile.getFileName());
                delegate.onChunkStarted(chunkIndex, totalChunks, chunkFile);
            }

            @Override
            public void onChunkCompleted(ChunkOutcome outcome) {
                delegate.onChunkCompleted(outcome);
            }

            @Override
            public void onLogMessage(String message) {
                artifacts.appendLog(message);
                delegate.onLogMessage(message);
            }
        };
    }

    public ExperimentConfig config() {
        return config;
    }

    public ExperimentState state() {
        return state;
    }

    public RunDirectory runDirectory() {
        return runDirectory;
    }

    public List<ChunkOutcome> outcomes() {
        return List.copyOf(outcomes);
    }

    public int totalChunkCount() {
        return config.orderedChunks().size();
    }

    public boolean hasMoreChunks() {
        return outcomes.size() < totalChunkCount() && !state.isTerminal();
    }

    public ExperimentSummary summary() {
        List<ChunkOutcome> snapshot = outcomes();
        long totalTksMillis = 0;
        double maxMemoryMb = 0.0;
        long cumulativeSequenceCount = 0;
        for (ChunkOutcome outcome : snapshot) {
            if (outcome.status() == ChunkOutcome.ChunkStatus.SUCCESS) {
                totalTksMillis += outcome.tksExecutionTimeMillis();
                maxMemoryMb = Math.max(maxMemoryMb, outcome.peakMemoryMb());
            }
            cumulativeSequenceCount = outcome.cumulativeSequenceCount();
        }

        Instant end = experimentEndTime != null ? experimentEndTime : Instant.now();
        long wallTimeMillis = experimentStartTime != null ? Duration.between(experimentStartTime, end).toMillis() : 0;

        return new ExperimentSummary(snapshot.size(), cumulativeSequenceCount, totalTksMillis, wallTimeMillis,
                maxMemoryMb, runDirectory.root(), state);
    }

    /**
     * Requests cancellation (project spec section 14). Safe to call from any
     * thread, including while a chunk is actively being processed on another
     * thread: in that case the active worker process is terminated immediately and
     * the in-flight {@link #runNextChunk()} call will report that chunk as
     * {@link ChunkOutcome.ChunkStatus#CANCELLED} once it unblocks. If the
     * experiment is currently idle (not started, or paused between chunks), it
     * transitions to {@link ExperimentState#CANCELLED} immediately.
     */
    public void cancel() {
        cancelRequested = true;

        Process process = activeWorkerProcess.get();
        if (process != null && process.isAlive()) {
            process.destroyForcibly();
        }

        synchronized (this) {
            if (state == ExperimentState.READY || state == ExperimentState.PAUSED) {
                transitionTo(ExperimentState.CANCELLED);
                experimentEndTime = Instant.now();
                // No new chunk outcome in this path - still persist the cancelled state.
                artifacts.recordStateOnly(outcomes(), summary(), experimentStartTime, experimentEndTime, state);
                artifacts.appendLog("Experiment cancelled while idle.");
            }
        }
    }

    /**
     * Processes exactly one pending chunk (append, then a fresh-JVM TKS run) and
     * returns its outcome ("Run Next Chunk" in the UI).
     *
     * @throws IllegalStateException if the experiment already finished, or no chunks remain
     */
    public ChunkOutcome runNextChunk() {
        synchronized (this) {
            if (!state.canRun()) {
                throw new IllegalStateException("Experiment has already finished with state " + state
                        + "; create a new ExperimentRunner to run again.");
            }
            if (!hasMoreChunks()) {
                throw new IllegalStateException("No pending chunks remain.");
            }
            if (experimentStartTime == null) {
                experimentStartTime = Instant.now();
            }
            transitionTo(ExperimentState.RUNNING);
        }

        int chunkIndex = outcomes.size() + 1;
        Path chunkFile = config.orderedChunks().get(chunkIndex - 1);
        listener.onChunkStarted(chunkIndex, totalChunkCount(), chunkFile);

        long endToEndStartNanos = System.nanoTime();
        ChunkOutcome outcome = processChunk(chunkIndex, chunkFile, endToEndStartNanos);

        synchronized (this) {
            outcomes.add(outcome);
            switch (outcome.status()) {
                case CANCELLED -> transitionTo(ExperimentState.CANCELLED);
                case FAILED -> transitionTo(ExperimentState.FAILED);
                case SUCCESS -> transitionTo(
                        chunkIndex == totalChunkCount() ? ExperimentState.COMPLETED : ExperimentState.PAUSED);
            }
            if (state.isTerminal()) {
                experimentEndTime = Instant.now();
            }
            // Incremental CSV/JSON write after every chunk so partial results survive failure.
            artifacts.recordAfterChunk(outcomes(), summary(), experimentStartTime, experimentEndTime, state, outcome);
        }

        listener.onChunkCompleted(outcome);
        return outcome;
    }

    /**
     * Processes every remaining chunk in order ("Run All" in the UI), stopping
     * early if a chunk fails or the experiment is cancelled (project spec
     * section 15: do not continue silently after a failure).
     */
    public List<ChunkOutcome> runAll() {
        List<ChunkOutcome> processed = new ArrayList<>();
        while (hasMoreChunks()) {
            processed.add(runNextChunk());
        }
        return processed;
    }

    private ChunkOutcome processChunk(int chunkIndex, Path chunkFile, long endToEndStartNanos) {
        if (!cumulativeInitialized) {
            try {
                cumulativeDatabase.initialize();
                cumulativeInitialized = true;
            } catch (IOException e) {
                return failureOutcome(chunkIndex, chunkFile, endToEndStartNanos, null,
                        "Failed to initialize cumulative database: " + e.getMessage());
            }
        }

        if (cancelRequested) {
            return cancelledOutcome(chunkIndex, chunkFile, null);
        }

        CumulativeDatabase.AppendResult appendResult;
        try {
            appendResult = cumulativeDatabase.appendChunk(chunkFile);
        } catch (IOException e) {
            listener.onLogMessage("Failed to append chunk " + chunkFile.getFileName() + ": " + e.getMessage());
            return failureOutcome(chunkIndex, chunkFile, endToEndStartNanos, null,
                    "Failed to append chunk to cumulative database: " + e.getMessage());
        }

        if (cancelRequested) {
            return cancelledOutcome(chunkIndex, chunkFile, appendResult);
        }

        Path outputFile = runDirectory.outputFileForChunkIndex(chunkIndex);
        WorkerRequest request = new WorkerRequest(
                cumulativeDatabase.cumulativeFilePath().toAbsolutePath().toString(),
                outputFile.toAbsolutePath().toString(),
                config.k(),
                config.tksParameters().minimumPatternLength(),
                config.tksParameters().maximumPatternLength(),
                config.tksParameters().maxGap(),
                config.tksParameters().showSequenceIdentifiers());

        WorkerProcessResult processResult;
        try {
            processResult = workerRunner.run(request, workerLaunchConfig, runDirectory.root(), activeWorkerProcess::set);
        } catch (IOException | InterruptedException e) {
            listener.onLogMessage(
                    "Worker process failed to launch for chunk " + chunkFile.getFileName() + ": " + e.getMessage());
            return failureOutcome(chunkIndex, chunkFile, endToEndStartNanos, appendResult,
                    "Worker process failed to launch: " + e.getMessage());
        } finally {
            activeWorkerProcess.set(null);
        }

        for (String line : processResult.stderrLines()) {
            listener.onLogMessage("[worker stderr, chunk " + chunkIndex + "] " + line);
        }

        if (cancelRequested) {
            return cancelledOutcome(chunkIndex, chunkFile, appendResult);
        }

        if (!processResult.isSuccessful()) {
            String message = describeWorkerFailure(processResult);
            listener.onLogMessage("Worker failed for chunk " + chunkFile.getFileName() + ": " + message);
            return failureOutcome(chunkIndex, chunkFile, endToEndStartNanos, appendResult, message);
        }

        WorkerMetrics metrics = processResult.metrics();
        long endToEndMillis = elapsedMillisSince(endToEndStartNanos);

        return new ChunkOutcome(chunkIndex, chunkFile.getFileName().toString(), appendResult.newSequenceCount(),
                appendResult.cumulativeSequenceCount(), appendResult.chunkSizeBytes(), appendResult.cumulativeSizeBytes(),
                appendResult.appendTimeMillis(), metrics.tksExecutionTimeMillis(), processResult.wallClockTimeMillis(),
                endToEndMillis, metrics.peakMemoryMb(), metrics.patternCount(), outputFile.toString(),
                ChunkOutcome.ChunkStatus.SUCCESS, null);
    }

    private String describeWorkerFailure(WorkerProcessResult processResult) {
        if (processResult.metrics() != null && processResult.metrics().errorMessage() != null) {
            return processResult.metrics().errorMessage();
        }
        return "Worker exited with code " + processResult.exitCode() + " and produced no usable metrics.";
    }

    private ChunkOutcome failureOutcome(int chunkIndex, Path chunkFile, long endToEndStartNanos,
            CumulativeDatabase.AppendResult appendResult, String message) {
        return new ChunkOutcome(chunkIndex, chunkFile.getFileName().toString(),
                appendResult != null ? appendResult.newSequenceCount() : 0,
                appendResult != null ? appendResult.cumulativeSequenceCount() : cumulativeDatabase.cumulativeSequenceCount(),
                appendResult != null ? appendResult.chunkSizeBytes() : 0,
                appendResult != null ? appendResult.cumulativeSizeBytes() : cumulativeDatabase.cumulativeSizeBytes(),
                appendResult != null ? appendResult.appendTimeMillis() : 0,
                0, 0, elapsedMillisSince(endToEndStartNanos), 0.0, 0, null,
                ChunkOutcome.ChunkStatus.FAILED, message);
    }

    private ChunkOutcome cancelledOutcome(int chunkIndex, Path chunkFile, CumulativeDatabase.AppendResult appendResult) {
        return new ChunkOutcome(chunkIndex, chunkFile.getFileName().toString(),
                appendResult != null ? appendResult.newSequenceCount() : 0,
                appendResult != null ? appendResult.cumulativeSequenceCount() : cumulativeDatabase.cumulativeSequenceCount(),
                appendResult != null ? appendResult.chunkSizeBytes() : 0,
                appendResult != null ? appendResult.cumulativeSizeBytes() : cumulativeDatabase.cumulativeSizeBytes(),
                appendResult != null ? appendResult.appendTimeMillis() : 0,
                0, 0, 0, 0.0, 0, null,
                ChunkOutcome.ChunkStatus.CANCELLED, "Cancelled by user request.");
    }

    private static long elapsedMillisSince(long startNanos) {
        return Math.max(0, (System.nanoTime() - startNanos) / 1_000_000);
    }

    private void transitionTo(ExperimentState newState) {
        if (state != newState) {
            state = newState;
            listener.onExperimentStateChanged(newState);
        }
    }
}
