package com.cumulativespmftks.worker;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Launches a fresh worker JVM ({@link TksWorkerMain}) for one TKS execution and
 * safely captures its result.
 *
 * <p>Stdout and stderr are drained concurrently on dedicated threads so that a
 * worker producing a lot of output on either stream can never deadlock the parent
 * (see project spec section 9).
 */
public final class WorkerProcessRunner implements WorkerRunner {

    private final Gson gson = new Gson();

    public WorkerProcessResult run(WorkerRequest request, WorkerLaunchConfig config, Path workingDirectory)
            throws IOException, InterruptedException {
        return run(request, config, workingDirectory, process -> { });
    }

    @Override
    public WorkerProcessResult run(WorkerRequest request, WorkerLaunchConfig config, Path workingDirectory,
            Consumer<Process> onProcessStarted) throws IOException, InterruptedException {
        Path requestFile = Files.createTempFile(workingDirectory, "worker-request-", ".json");
        try {
            Files.writeString(requestFile, gson.toJson(request), StandardCharsets.UTF_8);
            return launch(requestFile, config, onProcessStarted);
        } finally {
            Files.deleteIfExists(requestFile);
        }
    }

    private WorkerProcessResult launch(Path requestFile, WorkerLaunchConfig config, Consumer<Process> onProcessStarted)
            throws IOException, InterruptedException {
        List<String> command = new ArrayList<>();
        command.add(config.javaExecutable().toString());
        command.addAll(config.jvmArguments());
        command.add("-cp");
        command.add(config.classpath());
        command.add(TksWorkerMain.class.getName());
        command.add(requestFile.toString());

        ProcessBuilder builder = new ProcessBuilder(command);

        long startNanos = System.nanoTime();
        Process process = builder.start();
        onProcessStarted.accept(process);

        StreamGobbler stdoutGobbler = new StreamGobbler(process.getInputStream());
        StreamGobbler stderrGobbler = new StreamGobbler(process.getErrorStream());
        Thread stdoutThread = new Thread(stdoutGobbler, "cstks-worker-stdout-reader");
        Thread stderrThread = new Thread(stderrGobbler, "cstks-worker-stderr-reader");
        stdoutThread.start();
        stderrThread.start();

        int exitCode = process.waitFor();
        stdoutThread.join();
        stderrThread.join();

        long wallClockTimeMillis = Math.max(0, (System.nanoTime() - startNanos) / 1_000_000);

        List<String> stdoutLines = stdoutGobbler.lines();
        List<String> stderrLines = stderrGobbler.lines();
        WorkerMetrics metrics = parseMetrics(stdoutLines);

        return new WorkerProcessResult(exitCode, metrics, stdoutLines, stderrLines, wallClockTimeMillis);
    }

    private WorkerMetrics parseMetrics(List<String> stdoutLines) {
        for (String line : stdoutLines) {
            if (line.startsWith(TksWorkerMain.METRICS_PREFIX)) {
                try {
                    return gson.fromJson(line.substring(TksWorkerMain.METRICS_PREFIX.length()), WorkerMetrics.class);
                } catch (JsonSyntaxException e) {
                    return null;
                }
            }
        }
        return null;
    }

    private static final class StreamGobbler implements Runnable {
        private final InputStream inputStream;
        private final List<String> lines = new ArrayList<>();

        StreamGobbler(InputStream inputStream) {
            this.inputStream = inputStream;
        }

        @Override
        public void run() {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    synchronized (lines) {
                        lines.add(line);
                    }
                }
            } catch (IOException ignored) {
                // The stream ends when the process exits; nothing more to read.
            }
        }

        List<String> lines() {
            synchronized (lines) {
                return List.copyOf(lines);
            }
        }
    }
}
