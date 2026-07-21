package com.cumulativespmftks.input;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Validates a single SPMF chunk file and counts the sequences it contains.
 *
 * <p>Rules (see project spec section 7):
 * <ul>
 *   <li>Blank lines are ignored.</li>
 *   <li>Lines starting with {@code #}, {@code %}, or {@code @} are metadata/comments
 *       and are not counted as sequences.</li>
 *   <li>Every remaining line must end with {@code -2} once trailing whitespace is
 *       stripped.</li>
 * </ul>
 *
 * <p>The original chunk file is only ever read, never modified.
 */
public final class SpmfSequenceValidator {

    public record LineIssue(int lineNumber, String content, String reason) {
    }

    public record ChunkValidationResult(Path chunkFile, int sequenceCount, List<LineIssue> issues) {
        public boolean isValid() {
            return issues.isEmpty();
        }
    }

    public ChunkValidationResult validate(Path chunkFile) throws IOException {
        List<LineIssue> issues = new ArrayList<>();
        int sequenceCount = 0;

        List<String> lines = Files.readAllLines(chunkFile, StandardCharsets.UTF_8);
        for (int i = 0; i < lines.size(); i++) {
            String raw = lines.get(i);
            String trimmed = raw.strip();

            if (trimmed.isEmpty() || isCommentOrMetadata(trimmed)) {
                continue;
            }

            if (!trimmed.endsWith("-2")) {
                issues.add(new LineIssue(i + 1, raw, "SPMF sequence line does not end with \"-2\""));
                continue;
            }

            sequenceCount++;
        }

        return new ChunkValidationResult(chunkFile, sequenceCount, List.copyOf(issues));
    }

    public static boolean isCommentOrMetadata(String trimmedLine) {
        return trimmedLine.startsWith("#") || trimmedLine.startsWith("%") || trimmedLine.startsWith("@");
    }
}
