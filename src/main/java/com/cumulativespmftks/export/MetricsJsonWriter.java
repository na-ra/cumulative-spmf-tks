package com.cumulativespmftks.export;

import com.cumulativespmftks.experiment.ChunkOutcome;
import com.cumulativespmftks.experiment.ExperimentState;
import com.cumulativespmftks.experiment.ExperimentSummary;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Writes {@code metrics.json} as a complete snapshot after every completed chunk
 * (project spec section 12). Rewriting the whole file is intentional: readers always
 * see a self-consistent document, and partial experiments still leave a usable file
 * after a later failure.
 */
public final class MetricsJsonWriter {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final Path jsonFile;

    public MetricsJsonWriter(Path jsonFile) {
        this.jsonFile = jsonFile;
    }

    public synchronized void writeSnapshot(ReproducibilityMetadata metadata, Instant startTime, Instant endTime,
            ExperimentState state, List<ChunkOutcome> outcomes, ExperimentSummary summary) throws IOException {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("applicationName", metadata.applicationName());
        root.put("applicationVersion", metadata.applicationVersion());
        root.put("gitCommitHash", metadata.gitCommitHash());
        root.put("spmfJarPath", metadata.spmfJarPath());
        root.put("spmfJarSha256", metadata.spmfJarSha256());
        root.put("spmfJarSizeBytes", metadata.spmfJarSizeBytes());
        root.put("runtime", metadata.runtime());
        root.put("jvmArguments", metadata.jvmArguments());
        root.put("k", metadata.k());
        root.put("tksParameters", metadata.tksParameters());
        root.put("orderedChunks", metadata.orderedChunks());
        root.put("runDirectory", metadata.runDirectory());
        root.put("startTime", startTime != null ? startTime.toString() : null);
        root.put("endTime", endTime != null ? endTime.toString() : null);
        root.put("state", state != null ? state.name() : null);
        root.put("chunks", outcomes);
        root.put("totals", totalsMap(summary));
        root.put("failure", failureInfo(outcomes));

        Files.writeString(jsonFile, GSON.toJson(root) + System.lineSeparator(), StandardCharsets.UTF_8);
    }

    private static Map<String, Object> totalsMap(ExperimentSummary summary) {
        Map<String, Object> totals = new LinkedHashMap<>();
        if (summary == null) {
            return totals;
        }
        totals.put("totalChunksProcessed", summary.totalChunksProcessed());
        totals.put("cumulativeSequenceCount", summary.cumulativeSequenceCount());
        totals.put("totalTksExecutionTimeMillis", summary.totalTksExecutionTimeMillis());
        totals.put("totalExperimentWallTimeMillis", summary.totalExperimentWallTimeMillis());
        totals.put("maxPeakMemoryMb", summary.maxPeakMemoryMb());
        totals.put("maxPeakMemoryLabel", "SPMF peak heap memory estimate (MB)");
        totals.put("outputDirectory", summary.outputDirectory() != null ? summary.outputDirectory().toString() : null);
        totals.put("state", summary.state() != null ? summary.state().name() : null);
        return totals;
    }

    private static Map<String, Object> failureInfo(List<ChunkOutcome> outcomes) {
        for (int i = outcomes.size() - 1; i >= 0; i--) {
            ChunkOutcome outcome = outcomes.get(i);
            if (outcome.status() == ChunkOutcome.ChunkStatus.FAILED
                    || outcome.status() == ChunkOutcome.ChunkStatus.CANCELLED) {
                Map<String, Object> failure = new LinkedHashMap<>();
                failure.put("chunkIndex", outcome.chunkIndex());
                failure.put("chunkFileName", outcome.chunkFileName());
                failure.put("status", outcome.status().name());
                failure.put("errorMessage", outcome.errorMessage());
                return failure;
            }
        }
        return null;
    }
}
