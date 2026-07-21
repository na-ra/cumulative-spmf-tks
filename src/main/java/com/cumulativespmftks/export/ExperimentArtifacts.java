package com.cumulativespmftks.export;

import com.cumulativespmftks.cumulative.RunDirectory;
import com.cumulativespmftks.environment.JarInspector;
import com.cumulativespmftks.experiment.ChunkOutcome;
import com.cumulativespmftks.experiment.ExperimentConfig;
import com.cumulativespmftks.experiment.ExperimentState;
import com.cumulativespmftks.experiment.ExperimentSummary;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;

/**
 * Owns all on-disk reproducibility artifacts for one experiment run:
 * {@code experiment-config.json}, {@code experiment.log}, {@code metrics.csv}, and
 * {@code metrics.json} (project spec sections 8, 12, and 16).
 *
 * <p>CSV/JSON are updated after every completed chunk so a later failure still leaves
 * recoverable partial results. Export IO failures are reported through
 * {@code onExportWarning} rather than aborting the experiment itself.
 */
public final class ExperimentArtifacts implements AutoCloseable {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final RunDirectory runDirectory;
    private final MetricsCsvWriter csvWriter;
    private final MetricsJsonWriter jsonWriter;
    private final ExperimentLogWriter logWriter;
    private final Consumer<String> onExportWarning;

    private ReproducibilityMetadata metadata;
    private boolean initialized;

    public ExperimentArtifacts(RunDirectory runDirectory, Consumer<String> onExportWarning) {
        this.runDirectory = runDirectory;
        this.csvWriter = new MetricsCsvWriter(runDirectory.metricsCsvFile());
        this.jsonWriter = new MetricsJsonWriter(runDirectory.metricsJsonFile());
        this.logWriter = new ExperimentLogWriter(runDirectory.experimentLogFile());
        this.onExportWarning = onExportWarning != null ? onExportWarning : message -> { };
    }

    /**
     * Captures reproducibility metadata and writes {@code experiment-config.json},
     * opens {@code experiment.log}, and creates an empty {@code metrics.csv} header
     * plus an initial {@code metrics.json} snapshot. Safe to call more than once.
     */
    public synchronized void initialize(ExperimentConfig config) {
        if (initialized) {
            return;
        }
        try {
            metadata = ReproducibilityMetadata.capture(config, runDirectory.root(), new JarInspector());
            writeExperimentConfig();
            logWriter.open();
            logWriter.append("Experiment artifacts initialized in " + runDirectory.root().toAbsolutePath());
            csvWriter.ensureHeader();
            jsonWriter.writeSnapshot(metadata, null, null, ExperimentState.READY, List.of(), null);
            initialized = true;
        } catch (IOException e) {
            onExportWarning.accept("Failed to initialize experiment artifacts: " + e.getMessage());
        }
    }

    public synchronized void appendLog(String message) {
        if (!initialized) {
            return;
        }
        try {
            logWriter.append(message);
        } catch (IOException e) {
            onExportWarning.accept("Failed to write experiment.log: " + e.getMessage());
        }
    }

    /**
     * Appends one CSV row and rewrites {@code metrics.json} with the full current
     * experiment snapshot. Called after every chunk (success, failure, or cancel).
     */
    public synchronized void recordAfterChunk(List<ChunkOutcome> outcomes, ExperimentSummary summary,
            Instant startTime, Instant endTime, ExperimentState state, ChunkOutcome latestOutcome) {
        if (!initialized || metadata == null) {
            return;
        }
        try {
            if (latestOutcome != null) {
                csvWriter.appendRow(latestOutcome);
            }
            jsonWriter.writeSnapshot(metadata, startTime, endTime, state, outcomes, summary);
            logWriter.append("Recorded metrics for chunk "
                    + (latestOutcome != null ? latestOutcome.chunkIndex() : "?")
                    + " status=" + (latestOutcome != null ? latestOutcome.status() : "n/a"));
        } catch (IOException e) {
            onExportWarning.accept("Failed to update metrics after chunk: " + e.getMessage());
        }
    }

    /**
     * Rewrites {@code metrics.json} without appending a CSV row - used when the
     * experiment is cancelled while idle between chunks (no new chunk outcome).
     */
    public synchronized void recordStateOnly(List<ChunkOutcome> outcomes, ExperimentSummary summary,
            Instant startTime, Instant endTime, ExperimentState state) {
        if (!initialized || metadata == null) {
            return;
        }
        try {
            jsonWriter.writeSnapshot(metadata, startTime, endTime, state, outcomes, summary);
            logWriter.append("Experiment state updated to " + state);
        } catch (IOException e) {
            onExportWarning.accept("Failed to update metrics.json: " + e.getMessage());
        }
    }

    public boolean isInitialized() {
        return initialized;
    }

    public Path experimentConfigFile() {
        return runDirectory.experimentConfigFile();
    }

    private void writeExperimentConfig() throws IOException {
        String json = GSON.toJson(metadata.toConfigDocument()) + System.lineSeparator();
        Files.writeString(runDirectory.experimentConfigFile(), json, StandardCharsets.UTF_8);
    }

    @Override
    public synchronized void close() {
        try {
            logWriter.close();
        } catch (IOException e) {
            onExportWarning.accept("Failed to close experiment.log: " + e.getMessage());
        }
    }
}
