package com.cumulativespmftks.worker;

import ca.pfv.spmf.algorithms.sequentialpatterns.spam.AlgoTKS;
import ca.pfv.spmf.tools.MemoryLogger;
import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;

import java.io.FileNotFoundException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.PriorityQueue;

/**
 * Entry point for a fresh, isolated worker JVM that runs exactly one TKS execution.
 *
 * <p>Per the project spec (section 9), the original {@code AlgoTKS} implementation is
 * never modified, extended, or reused across executions: this class only constructs
 * a brand-new {@code AlgoTKS} instance, calls its public API, and reports the result.
 * Every run happens in its own process, so there is no TKS state to accidentally
 * carry over between chunks.
 *
 * <p>Usage: {@code java ... com.cumulativespmftks.worker.TksWorkerMain <path-to-request.json>}.
 * Exactly one structured metrics line (prefixed with {@link #METRICS_PREFIX}) is
 * printed to stdout, success or failure; no other console text should ever need to
 * be parsed by the caller.
 */
public final class TksWorkerMain {

    public static final String METRICS_PREFIX = "CSTKS_METRICS=";

    private static final Gson GSON = new Gson();

    private TksWorkerMain() {
    }

    public static void main(String[] args) {
        System.exit(run(args));
    }

    /**
     * Runs the worker and returns the process exit code, without calling
     * {@link System#exit(int)} - kept separate from {@link #main(String[])} so it can
     * be unit-tested in-process.
     */
    static int run(String[] args) {
        if (args.length != 1) {
            printFailureMetrics("Expected exactly one argument (path to a worker request JSON file), got "
                    + args.length + ".");
            return 2;
        }

        WorkerRequest request;
        try {
            String content = Files.readString(Path.of(args[0]), StandardCharsets.UTF_8);
            request = GSON.fromJson(content, WorkerRequest.class);
        } catch (JsonSyntaxException e) {
            printFailureMetrics("Worker request file is not valid JSON: " + e.getMessage());
            return 2;
        } catch (Exception e) {
            printFailureMetrics("Failed to read worker request file '" + args[0] + "': " + e.getMessage());
            return 2;
        }

        String validationError = validate(request);
        if (validationError != null) {
            printFailureMetrics(validationError);
            return 2;
        }

        try {
            WorkerMetrics metrics = executeTks(request);
            System.out.println(METRICS_PREFIX + GSON.toJson(metrics));
            return 0;
        } catch (Throwable t) {
            // Catch Throwable (not just Exception): OutOfMemoryError and similar must
            // still result in a clean, structured failure report rather than a bare stack trace.
            t.printStackTrace();
            printFailureMetrics(describeThrowable(t));
            return 1;
        }
    }

    private static String validate(WorkerRequest request) {
        if (request == null) {
            return "Worker request JSON did not parse into a valid request object.";
        }
        if (request.inputPath() == null || request.inputPath().isBlank()) {
            return "Worker request is missing a required inputPath.";
        }
        if (request.outputPath() == null || request.outputPath().isBlank()) {
            return "Worker request is missing a required outputPath.";
        }
        if (request.k() <= 0) {
            return "Worker request k must be a positive integer, but was: " + request.k();
        }
        return null;
    }

    private static WorkerMetrics executeTks(WorkerRequest request) throws Exception {
        // AlgoTKS does not throw for a missing/unreadable input file - it silently returns
        // an empty result instead - so this is checked explicitly to avoid reporting a
        // false "success" with zero patterns when the real problem is a bad input path.
        Path inputPath = Path.of(request.inputPath());
        if (!Files.isRegularFile(inputPath)) {
            throw new FileNotFoundException("Cumulative input file does not exist: " + inputPath.toAbsolutePath());
        }

        AlgoTKS algo = new AlgoTKS();

        if (request.minimumPatternLength() != null) {
            algo.setMinimumPatternLength(request.minimumPatternLength());
        }
        if (request.maximumPatternLength() != null) {
            algo.setMaximumPatternLength(request.maximumPatternLength());
        }
        if (request.maxGap() != null) {
            algo.setMaxGap(request.maxGap());
        }
        if (request.showSequenceIdentifiers() != null) {
            algo.showSequenceIdentifiersInOutput(request.showSequenceIdentifiers());
        }

        long startNanos = System.nanoTime();
        PriorityQueue<?> patterns = algo.runAlgorithm(request.inputPath(), request.outputPath(), request.k());
        long elapsedMillis = Math.max(0, (System.nanoTime() - startNanos) / 1_000_000);

        // runAlgorithm(...) only computes the result; it must be explicitly written to disk.
        algo.writeResultTofile(request.outputPath());

        double peakMemoryMb = MemoryLogger.getInstance().getMaxMemory();
        int patternCount = patterns != null ? patterns.size() : 0;

        return new WorkerMetrics(WorkerMetrics.Status.SUCCESS, elapsedMillis, peakMemoryMb, patternCount,
                request.outputPath(), null);
    }

    private static void printFailureMetrics(String message) {
        WorkerMetrics metrics = new WorkerMetrics(WorkerMetrics.Status.FAILURE, 0, 0.0, 0, null, message);
        System.out.println(METRICS_PREFIX + GSON.toJson(metrics));
    }

    private static String describeThrowable(Throwable t) {
        String message = t.getMessage();
        return t.getClass().getName() + (message != null ? ": " + message : "");
    }
}
