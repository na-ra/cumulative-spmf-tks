package com.cumulativespmftks.export;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Append-only UTF-8 writer for {@code experiment.log}. Technical details and worker
 * stderr lines are retained here even when the UI shows only concise messages
 * (project spec section 15).
 */
public final class ExperimentLogWriter implements AutoCloseable {

    private static final DateTimeFormatter TIMESTAMP_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final Path logFile;
    private BufferedWriter writer;

    public ExperimentLogWriter(Path logFile) {
        this.logFile = logFile;
    }

    public synchronized void open() throws IOException {
        if (writer != null) {
            return;
        }
        writer = Files.newBufferedWriter(logFile, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    public synchronized void append(String message) throws IOException {
        open();
        writer.write(LocalDateTime.now().format(TIMESTAMP_FORMAT));
        writer.write(" ");
        writer.write(message != null ? message : "");
        writer.newLine();
        writer.flush();
    }

    @Override
    public synchronized void close() throws IOException {
        if (writer != null) {
            writer.close();
            writer = null;
        }
    }
}
