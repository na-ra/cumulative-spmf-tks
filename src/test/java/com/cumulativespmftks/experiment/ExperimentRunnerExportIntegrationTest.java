package com.cumulativespmftks.experiment;

import com.cumulativespmftks.cumulative.RunDirectory;
import com.cumulativespmftks.export.MetricsCsvWriter;
import com.cumulativespmftks.worker.WorkerLaunchConfig;
import com.cumulativespmftks.worker.WorkerMetrics;
import com.cumulativespmftks.worker.WorkerProcessResult;
import com.cumulativespmftks.worker.WorkerRequest;
import com.cumulativespmftks.worker.WorkerRunner;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that {@link ExperimentRunner} automatically persists incremental export
 * artifacts, including when a later chunk fails (partial CSV/JSON survive).
 */
class ExperimentRunnerExportIntegrationTest {

    private static final Path CHUNK_1 = Path.of("sample-data", "chunks", "chunk_1.txt");
    private static final Path CHUNK_2 = Path.of("sample-data", "chunks", "chunk_2.txt");

    @Test
    void runAll_writesIncrementalArtifactsAndPreservesPartialResultsOnFailure(@TempDir Path tempDir)
            throws Exception {
        AtomicInteger calls = new AtomicInteger();
        WorkerRunner scripted = (WorkerRequest request, WorkerLaunchConfig config, Path workingDirectory,
                Consumer<Process> onProcessStarted) -> {
            onProcessStarted.accept(null);
            int call = calls.incrementAndGet();
            if (call == 1) {
                WorkerMetrics metrics = new WorkerMetrics(WorkerMetrics.Status.SUCCESS, 11, 3.5, 2,
                        request.outputPath(), null);
                return new WorkerProcessResult(0, metrics, List.of(), List.of(), 50);
            }
            WorkerMetrics metrics = new WorkerMetrics(WorkerMetrics.Status.FAILURE, 0, 0.0, 0, null,
                    "simulated TKS failure");
            return new WorkerProcessResult(1, metrics, List.of(), List.of("stderr detail"), 5);
        };

        ExperimentConfig config = new ExperimentConfig(Path.of("libs", "spmf.jar"), List.of(CHUNK_1, CHUNK_2),
                tempDir.resolve("runs"), 2, TksParameters.DEFAULTS, List.of("-Xmx128m"));
        RunDirectory runDirectory = RunDirectory.createNew(tempDir.resolve("runs"));
        WorkerLaunchConfig launchConfig = WorkerLaunchConfig.defaultForCurrentJvm(Path.of("libs", "spmf.jar"),
                List.of("-Xmx128m"));
        ExperimentRunner runner = new ExperimentRunner(config, runDirectory, launchConfig, scripted,
                ExperimentListener.NO_OP);

        assertTrue(Files.isRegularFile(runDirectory.experimentConfigFile()),
                "experiment-config.json should exist as soon as the runner is constructed");
        assertEquals(MetricsCsvWriter.HEADER,
                Files.readAllLines(runDirectory.metricsCsvFile(), StandardCharsets.UTF_8).get(0));

        List<ChunkOutcome> processed = runner.runAll();

        assertEquals(2, processed.size());
        assertEquals(ExperimentState.FAILED, runner.state());
        assertEquals(ChunkOutcome.ChunkStatus.SUCCESS, processed.get(0).status());
        assertEquals(ChunkOutcome.ChunkStatus.FAILED, processed.get(1).status());

        List<String> csvLines = Files.readAllLines(runDirectory.metricsCsvFile(), StandardCharsets.UTF_8);
        assertEquals(3, csvLines.size(), "header + successful chunk + failed chunk");
        assertTrue(csvLines.get(1).contains("SUCCESS"));
        assertTrue(csvLines.get(2).contains("FAILED"));

        JsonObject metricsJson = JsonParser
                .parseString(Files.readString(runDirectory.metricsJsonFile(), StandardCharsets.UTF_8))
                .getAsJsonObject();
        assertEquals(2, metricsJson.getAsJsonArray("chunks").size());
        assertEquals("FAILED", metricsJson.get("state").getAsString());
        assertEquals("simulated TKS failure", metricsJson.getAsJsonObject("failure").get("errorMessage").getAsString());

        String log = Files.readString(runDirectory.experimentLogFile(), StandardCharsets.UTF_8);
        assertTrue(log.contains("stderr detail") || log.contains("Worker failed") || log.contains("Starting chunk"));
    }
}
