package com.cumulativespmftks.input;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpmfSequenceValidatorTest {

    private final SpmfSequenceValidator validator = new SpmfSequenceValidator();

    @Test
    void validate_countsOnlyValidSequenceLines(@TempDir Path dir) throws IOException {
        Path chunk = dir.resolve("chunk.txt");
        Files.writeString(chunk, String.join("\n",
                "# a comment line",
                "1 -1 2 -1 3 -1 -2",
                "",
                "% metadata line",
                "@some-attribute",
                "1 2 -1 3 -1 -2",
                "2 -1 4 -1 -2",
                ""));

        SpmfSequenceValidator.ChunkValidationResult result = validator.validate(chunk);

        assertTrue(result.isValid());
        assertEquals(3, result.sequenceCount());
    }

    @Test
    void validate_flagsLineNotEndingWithMinusTwo(@TempDir Path dir) throws IOException {
        Path chunk = dir.resolve("chunk.txt");
        Files.writeString(chunk, "1 -1 2 -1 3\n1 -1 2 -1 -2\n");

        SpmfSequenceValidator.ChunkValidationResult result = validator.validate(chunk);

        assertFalse(result.isValid());
        assertEquals(1, result.issues().size());
        assertEquals(1, result.issues().get(0).lineNumber());
        assertEquals(1, result.sequenceCount());
    }

    @Test
    void isCommentOrMetadata_recognizesAllThreePrefixes() {
        assertTrue(SpmfSequenceValidator.isCommentOrMetadata("# comment"));
        assertTrue(SpmfSequenceValidator.isCommentOrMetadata("% metadata"));
        assertTrue(SpmfSequenceValidator.isCommentOrMetadata("@attribute"));
        assertFalse(SpmfSequenceValidator.isCommentOrMetadata("1 -1 2 -1 -2"));
    }

    @Test
    void validate_blankFile_hasZeroSequencesAndNoIssues(@TempDir Path dir) throws IOException {
        Path chunk = dir.resolve("chunk.txt");
        Files.writeString(chunk, "\n\n");

        SpmfSequenceValidator.ChunkValidationResult result = validator.validate(chunk);

        assertTrue(result.isValid());
        assertEquals(0, result.sequenceCount());
    }
}
