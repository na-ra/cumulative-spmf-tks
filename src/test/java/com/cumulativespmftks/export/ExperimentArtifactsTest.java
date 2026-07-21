package com.cumulativespmftks.export;

import com.cumulativespmftks.cumulative.RunDirectory;
import com.cumulativespmftks.experiment.ChunkOutcome;
import com.cumulativespmftks.experiment.ExperimentConfig;
import com.cumulativespmftks.experiment.ExperimentState;
import com.cumulativespmftks.experiment.ExperimentSummary;
import com.cumulativespmftks.experiment.TksParameters;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExperimentArtifactsTest {

    private static final Path CHUNK_1 = Path.of("sample-data", "chunks", "chunk_1.txt");
    private static final Path CHUNK_2 = Path.of("sample-data", "chunks", "chunk_2.txt");

    @Test
    void initialize_writesConfigLogAndEmptyMetricsSkeleton(@TempDir Path tempDir) throws Exception {
        RunDirectory runDirectory = RunDirectory.createNew(tempDir.resolve("runs"));
        ExperimentConfig config = new ExperimentConfig(Path.of("libs", "spmf.jar"), List.of(CHUNK_1, CHUNK_2),
                tempDir.resolve("runs"), 5, TksParameters.DEFAULTS, List.of("-Xmx256m"));

        try (ExperimentArtifacts artifacts = new ExperimentArtifacts(runDirectory, warning -> { })) {
            artifacts.initialize(config);

            assertTrue(Files.isRegularFile(runDirectory.experimentConfigFile()));
            assertTrue(Files.isRegularFile(runDirectory.experimentLogFile()));
            assertTrue(Files.isRegularFile(runDirectory.metricsCsvFile()));
            assertTrue(Files.isRegularFile(runDirectory.metricsJsonFile()));

            String configJson = Files.readString(runDirectory.experimentConfigFile(), StandardCharsets.UTF_8);
            JsonObject configObject = JsonParser.parseString(configJson).getAsJsonObject();
            assertEquals(5, configObject.get("k").getAsInt());
            assertEquals("-Xmx256m", configObject.getAsJsonArray("jvmArguments").get(0).getAsString());
            assertTrue(configObject.has("spmfJarSha256"));
            assertTrue(configObject.has("runtime"));
            assertTrue(configObject.has("applicationVersion"));
            assertEquals(2, configObject.getAsJsonArray("orderedChunks").size());

            List<String> csvLines = Files.readAllLines(runDirectory.metricsCsvFile(), StandardCharsets.UTF_8);
            assertEquals(1, csvLines.size(), "only the header should exist before any chunk completes");
            assertEquals(MetricsCsvWriter.HEADER, csvLines.get(0));
        }
    }

    @Test
    void recordAfterChunk_appendsCsvAndRewritesJsonIncrementally(@TempDir Path tempDir) throws Exception {
        RunDirectory runDirectory = RunDirectory.createNew(tempDir.resolve("runs"));
        ExperimentConfig config = new ExperimentConfig(Path.of("libs", "spmf.jar"), List.of(CHUNK_1, CHUNK_2),
                tempDir.resolve("runs"), 2, TksParameters.DEFAULTS, List.of());

        List<String> warnings = new ArrayList<>();
        try (ExperimentArtifacts artifacts = new ExperimentArtifacts(runDirectory, warnings::add)) {
            artifacts.initialize(config);

            ChunkOutcome first = successOutcome(1, "chunk_1.txt", 3, 3, 10.0);
            ExperimentSummary summaryAfterFirst = new ExperimentSummary(1, 3, 10, 20, 10.0, runDirectory.root(),
                    ExperimentState.PAUSED);
            artifacts.recordAfterChunk(List.of(first), summaryAfterFirst, Instant.parse("2026-07-18T10:00:00Z"),
                    null, ExperimentState.PAUSED, first);

            List<String> csvAfterFirst = Files.readAllLines(runDirectory.metricsCsvFile(), StandardCharsets.UTF_8);
            assertEquals(2, csvAfterFirst.size());

            JsonObject jsonAfterFirst = JsonParser
                    .parseString(Files.readString(runDirectory.metricsJsonFile(), StandardCharsets.UTF_8))
                    .getAsJsonObject();
            assertEquals(1, jsonAfterFirst.getAsJsonArray("chunks").size());
            assertEquals("PAUSED", jsonAfterFirst.get("state").getAsString());
            assertEquals(10.0, jsonAfterFirst.getAsJsonObject("totals").get("maxPeakMemoryMb").getAsDouble());
            assertEquals("SPMF peak heap memory estimate (MB)",
                    jsonAfterFirst.getAsJsonObject("totals").get("maxPeakMemoryLabel").getAsString());

            // Simulate a later failure: second chunk fails - partial CSV/JSON must remain usable.
            ChunkOutcome second = new ChunkOutcome(2, "chunk_2.txt", 3, 6, 10, 20, 1, 0, 0, 5, 0.0, 0, null,
                    ChunkOutcome.ChunkStatus.FAILED, "worker crashed");
            ExperimentSummary summaryAfterFail = new ExperimentSummary(2, 6, 10, 40, 10.0, runDirectory.root(),
                    ExperimentState.FAILED);
            artifacts.recordAfterChunk(List.of(first, second), summaryAfterFail, Instant.parse("2026-07-18T10:00:00Z"),
                    Instant.parse("2026-07-18T10:00:40Z"), ExperimentState.FAILED, second);

            List<String> csvAfterFail = Files.readAllLines(runDirectory.metricsCsvFile(), StandardCharsets.UTF_8);
            assertEquals(3, csvAfterFail.size());
            assertTrue(csvAfterFail.get(2).contains("FAILED"));

            JsonObject jsonAfterFail = JsonParser
                    .parseString(Files.readString(runDirectory.metricsJsonFile(), StandardCharsets.UTF_8))
                    .getAsJsonObject();
            assertEquals(2, jsonAfterFail.getAsJsonArray("chunks").size());
            assertEquals("FAILED", jsonAfterFail.get("state").getAsString());
            assertEquals("worker crashed",
                    jsonAfterFail.getAsJsonObject("failure").get("errorMessage").getAsString());
            assertFalse(jsonAfterFail.get("endTime").isJsonNull());
        }
        assertTrue(warnings.isEmpty(), "no export warnings expected for this happy-path write sequence");
    }

    private static ChunkOutcome successOutcome(int index, String name, int newSeq, long cumSeq, double memoryMb) {
        return new ChunkOutcome(index, name, newSeq, cumSeq, 100, 200, 1, 10, 15, 20, memoryMb, 2,
                "outputs/tks_after_chunk_00" + index + ".txt", ChunkOutcome.ChunkStatus.SUCCESS, null);
    }
}
