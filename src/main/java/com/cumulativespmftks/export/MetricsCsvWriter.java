package com.cumulativespmftks.export;

import com.cumulativespmftks.experiment.ChunkOutcome;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Incremental UTF-8 CSV writer for {@code metrics.csv} (project spec section 12).
 * Writes a stable header once, then appends one row after every completed chunk so
 * partial results survive a later failure.
 */
public final class MetricsCsvWriter {

    public static final String HEADER = String.join(",",
            "chunk_index",
            "chunk_filename",
            "new_sequence_count",
            "cumulative_sequence_count",
            "chunk_size_bytes",
            "cumulative_size_bytes",
            "append_time_ms",
            "tks_execution_time_ms",
            "worker_wall_clock_time_ms",
            "end_to_end_time_ms",
            "spmf_peak_heap_memory_mb",
            "pattern_count",
            "output_file_path",
            "status",
            "error_message");

    private final Path csvFile;
    private boolean headerWritten;

    public MetricsCsvWriter(Path csvFile) {
        this.csvFile = csvFile;
    }

    public synchronized void ensureHeader() throws IOException {
        if (headerWritten || Files.exists(csvFile)) {
            headerWritten = Files.exists(csvFile);
            return;
        }
        Files.writeString(csvFile, HEADER + System.lineSeparator(), StandardCharsets.UTF_8,
                StandardOpenOption.CREATE_NEW);
        headerWritten = true;
    }

    public synchronized void appendRow(ChunkOutcome outcome) throws IOException {
        ensureHeader();
        String row = String.join(",",
                Integer.toString(outcome.chunkIndex()),
                escape(outcome.chunkFileName()),
                Integer.toString(outcome.newSequenceCount()),
                Long.toString(outcome.cumulativeSequenceCount()),
                Long.toString(outcome.chunkSizeBytes()),
                Long.toString(outcome.cumulativeSizeBytes()),
                Long.toString(outcome.appendTimeMillis()),
                Long.toString(outcome.tksExecutionTimeMillis()),
                Long.toString(outcome.workerWallClockTimeMillis()),
                Long.toString(outcome.endToEndTimeMillis()),
                Double.toString(outcome.peakMemoryMb()),
                Integer.toString(outcome.patternCount()),
                escape(outcome.outputFilePath()),
                escape(outcome.status().name()),
                escape(outcome.errorMessage()));
        try (BufferedWriter writer = Files.newBufferedWriter(csvFile, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
            writer.write(row);
            writer.newLine();
        }
    }

    /** RFC 4180-style CSV escaping: quote when needed; double embedded quotes. */
    static String escape(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuotes = value.contains(",") || value.contains("\"") || value.contains("\n")
                || value.contains("\r");
        if (!needsQuotes) {
            return value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
