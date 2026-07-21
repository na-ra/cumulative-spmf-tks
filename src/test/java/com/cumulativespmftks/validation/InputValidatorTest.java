package com.cumulativespmftks.validation;

import com.cumulativespmftks.validation.InputValidator.InputValidationRequest;
import com.cumulativespmftks.validation.InputValidator.InputValidationResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InputValidatorTest {

    private static final Path SAMPLE_CHUNKS_DIR = Path.of("sample-data", "chunks");
    private static final Path SUPPLIED_JAR_PATH = Path.of("libs", "spmf.jar");

    private final InputValidator validator = new InputValidator();

    @Test
    void validate_happyPath_reportsOrderedChunksAndTotalSequenceCount(@TempDir Path outputDir) {
        InputValidationRequest request = new InputValidationRequest(SAMPLE_CHUNKS_DIR, outputDir, SUPPLIED_JAR_PATH, 3);

        InputValidationResult result = validator.validate(request);

        assertTrue(result.isSuccessful(), () -> "Unexpected errors: " + result.errors());
        assertEquals(2, result.orderedChunks().size());
        assertEquals(6, result.totalSequenceCount());
        assertFalse(result.manifestUsed());
    }

    @Test
    void validate_negativeK_reportsError(@TempDir Path outputDir) {
        InputValidationRequest request = new InputValidationRequest(SAMPLE_CHUNKS_DIR, outputDir, SUPPLIED_JAR_PATH, -1);

        InputValidationResult result = validator.validate(request);

        assertFalse(result.isSuccessful());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("positive integer")));
    }

    @Test
    void validate_missingChunkDirectory_reportsErrorAlongsideOtherErrors(@TempDir Path outputDir) {
        Path missingChunkDir = outputDir.resolve("does-not-exist");
        InputValidationRequest request = new InputValidationRequest(missingChunkDir, outputDir, SUPPLIED_JAR_PATH, 0);

        InputValidationResult result = validator.validate(request);

        assertFalse(result.isSuccessful());
        // Both the k error and the missing-directory error must be reported together.
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("positive integer")));
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("does not exist")));
    }

    @Test
    void validate_missingJar_reportsError(@TempDir Path outputDir) {
        Path missingJar = outputDir.resolve("no-such.jar");
        InputValidationRequest request = new InputValidationRequest(SAMPLE_CHUNKS_DIR, outputDir, missingJar, 5);

        InputValidationResult result = validator.validate(request);

        assertFalse(result.isSuccessful());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("not found")));
    }

    @Test
    void validate_outputPathBlockedByExistingFile_reportsError(@TempDir Path parentDir) throws IOException {
        Path blockingFile = parentDir.resolve("blocked-output");
        Files.writeString(blockingFile, "not a directory");

        InputValidationRequest request = new InputValidationRequest(SAMPLE_CHUNKS_DIR, blockingFile, SUPPLIED_JAR_PATH, 5);

        InputValidationResult result = validator.validate(request);

        assertFalse(result.isSuccessful());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("not writable")));
    }
}
