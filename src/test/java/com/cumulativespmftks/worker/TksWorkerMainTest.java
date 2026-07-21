package com.cumulativespmftks.worker;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.IntSupplier;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Exercises {@link TksWorkerMain}'s argument/request validation and structured
 * failure reporting without needing the real SPMF jar or a matching Java runtime -
 * these are pure request-handling failure paths that never touch {@code AlgoTKS}.
 */
class TksWorkerMainTest {

    @Test
    void run_withWrongArgumentCount_reportsStructuredFailure() {
        CapturedRun captured = captureStdout(() -> TksWorkerMain.run(new String[0]));

        assertNotEquals(0, captured.exitCode());
        assertTrue(captured.stdout().contains(TksWorkerMain.METRICS_PREFIX));
        assertTrue(captured.stdout().contains("FAILURE"));
    }

    @Test
    void run_withMissingRequestFile_reportsStructuredFailure(@TempDir Path dir) {
        Path missing = dir.resolve("does-not-exist.json");

        CapturedRun captured = captureStdout(() -> TksWorkerMain.run(new String[] {missing.toString()}));

        assertNotEquals(0, captured.exitCode());
        assertTrue(captured.stdout().contains(TksWorkerMain.METRICS_PREFIX));
    }

    @Test
    void run_withMalformedJson_reportsStructuredFailure(@TempDir Path dir) throws Exception {
        Path requestFile = dir.resolve("request.json");
        Files.writeString(requestFile, "{ this is not valid json", StandardCharsets.UTF_8);

        CapturedRun captured = captureStdout(() -> TksWorkerMain.run(new String[] {requestFile.toString()}));

        assertNotEquals(0, captured.exitCode());
        assertTrue(captured.stdout().contains(TksWorkerMain.METRICS_PREFIX));
        assertTrue(captured.stdout().contains("FAILURE"));
    }

    @Test
    void run_withNonPositiveK_reportsStructuredFailureWithoutTouchingAlgoTks(@TempDir Path dir) throws Exception {
        Path requestFile = dir.resolve("request.json");
        Files.writeString(requestFile,
                "{\"inputPath\": \"in.spmf\", \"outputPath\": \"out.txt\", \"k\": 0}", StandardCharsets.UTF_8);

        CapturedRun captured = captureStdout(() -> TksWorkerMain.run(new String[] {requestFile.toString()}));

        assertNotEquals(0, captured.exitCode());
        assertTrue(captured.stdout().contains("positive integer"));
    }

    @Test
    void run_withBlankInputPath_reportsStructuredFailure(@TempDir Path dir) throws Exception {
        Path requestFile = dir.resolve("request.json");
        Files.writeString(requestFile,
                "{\"inputPath\": \"\", \"outputPath\": \"out.txt\", \"k\": 5}", StandardCharsets.UTF_8);

        CapturedRun captured = captureStdout(() -> TksWorkerMain.run(new String[] {requestFile.toString()}));

        assertNotEquals(0, captured.exitCode());
        assertTrue(captured.stdout().contains("inputPath"));
    }

    private record CapturedRun(int exitCode, String stdout) {
    }

    private static CapturedRun captureStdout(IntSupplier action) {
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        System.setOut(new PrintStream(buffer, true, StandardCharsets.UTF_8));
        try {
            int exitCode = action.getAsInt();
            System.out.flush();
            return new CapturedRun(exitCode, buffer.toString(StandardCharsets.UTF_8));
        } finally {
            System.setOut(original);
        }
    }
}
