package com.cumulativespmftks.experiment;

import com.cumulativespmftks.validation.InputValidator;

import java.nio.file.Path;
import java.util.List;

/**
 * Everything one experiment needs to run, fully resolved: an already-ordered chunk
 * list (manifest or natural-numeric order already applied - see project spec
 * section 6), the JAR to run TKS from, where to create the run directory, and the
 * TKS/JVM settings that must stay identical for every chunk in the experiment.
 */
public record ExperimentConfig(
        Path jarPath,
        List<Path> orderedChunks,
        Path runsBaseDirectory,
        int k,
        TksParameters tksParameters,
        List<String> jvmArguments) {

    public ExperimentConfig {
        if (orderedChunks == null || orderedChunks.isEmpty()) {
            throw new IllegalArgumentException("orderedChunks must contain at least one chunk file.");
        }
        if (k <= 0) {
            throw new IllegalArgumentException("k must be a positive integer, but was: " + k);
        }
        orderedChunks = List.copyOf(orderedChunks);
        tksParameters = tksParameters != null ? tksParameters : TksParameters.DEFAULTS;
        jvmArguments = jvmArguments != null ? List.copyOf(jvmArguments) : List.of();
    }

    /** Convenience factory built directly from an already-successful {@link InputValidator} result. */
    public static ExperimentConfig fromValidatedChunks(List<InputValidator.ChunkSummary> orderedChunkSummaries,
            Path jarPath, Path runsBaseDirectory, int k, TksParameters tksParameters, List<String> jvmArguments) {
        List<Path> chunkFiles = orderedChunkSummaries.stream().map(InputValidator.ChunkSummary::file).toList();
        return new ExperimentConfig(jarPath, chunkFiles, runsBaseDirectory, k, tksParameters, jvmArguments);
    }
}
