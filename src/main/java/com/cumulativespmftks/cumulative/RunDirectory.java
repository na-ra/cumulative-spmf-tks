package com.cumulativespmftks.cumulative;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Owns the on-disk layout for a single experiment run, e.g. {@code runs/2026-07-18_16-30-45/}.
 *
 * <p>Every experiment gets a brand-new, uniquely named directory so that a new run
 * can never accidentally write into an older experiment's files (see project spec
 * section 8). The directory name is timestamp-based; if two runs are started within
 * the same second, a numeric suffix is appended to keep names unique.
 */
public final class RunDirectory {

    private static final DateTimeFormatter RUN_ID_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss").withZone(ZoneId.systemDefault());

    private final Path root;

    private RunDirectory(Path root) {
        this.root = root;
    }

    public static RunDirectory createNew(Path runsBaseDirectory) throws IOException {
        return createNew(runsBaseDirectory, Instant.now());
    }

    /** Package-visible overload so tests can pass a fixed timestamp for deterministic assertions. */
    static RunDirectory createNew(Path runsBaseDirectory, Instant timestamp) throws IOException {
        Files.createDirectories(runsBaseDirectory);

        String runId = RUN_ID_FORMAT.format(timestamp);
        Path runPath = uniqueRunPath(runsBaseDirectory, runId);

        Files.createDirectories(runPath);
        Files.createDirectories(runPath.resolve("outputs"));

        return new RunDirectory(runPath);
    }

    private static Path uniqueRunPath(Path base, String runId) {
        Path candidate = base.resolve(runId);
        int suffix = 2;
        while (Files.exists(candidate)) {
            candidate = base.resolve(runId + "_" + suffix);
            suffix++;
        }
        return candidate;
    }

    public Path root() {
        return root;
    }

    public Path outputsDirectory() {
        return root.resolve("outputs");
    }

    public Path cumulativeDatabaseFile() {
        return root.resolve("cumulative.spmf");
    }

    public Path metricsCsvFile() {
        return root.resolve("metrics.csv");
    }

    public Path metricsJsonFile() {
        return root.resolve("metrics.json");
    }

    public Path experimentConfigFile() {
        return root.resolve("experiment-config.json");
    }

    public Path experimentLogFile() {
        return root.resolve("experiment.log");
    }

    /**
     * Path for the Top-K output of the given 1-based chunk index, e.g.
     * {@code outputs/tks_after_chunk_001.txt}. Zero-padded to 3 digits but grows
     * automatically for experiments with 1000+ chunks.
     */
    public Path outputFileForChunkIndex(int chunkIndex) {
        return outputsDirectory().resolve(String.format("tks_after_chunk_%03d.txt", chunkIndex));
    }
}
