package com.cumulativespmftks.validation;

import com.cumulativespmftks.input.ChunkDiscovery;
import com.cumulativespmftks.input.ChunkDiscoveryException;
import com.cumulativespmftks.input.ManifestParseException;
import com.cumulativespmftks.input.SpmfSequenceValidator;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Runs every pre-experiment check described in the project spec (section 7) that
 * is not already covered by {@link PreflightValidator}: chunk-directory validity,
 * manifest/natural ordering resolution, per-chunk SPMF line validation, output
 * directory writability, and the {@code k} parameter.
 *
 * <p>All checks are performed and collected rather than failing fast, so the UI can
 * show the user a complete picture of what needs to be fixed.
 */
public final class InputValidator {

    private final ChunkDiscovery chunkDiscovery;
    private final SpmfSequenceValidator sequenceValidator;
    private final PreflightValidator preflightValidator;

    public InputValidator() {
        this(new ChunkDiscovery(), new SpmfSequenceValidator(), new PreflightValidator());
    }

    public InputValidator(ChunkDiscovery chunkDiscovery, SpmfSequenceValidator sequenceValidator,
            PreflightValidator preflightValidator) {
        this.chunkDiscovery = chunkDiscovery;
        this.sequenceValidator = sequenceValidator;
        this.preflightValidator = preflightValidator;
    }

    public record InputValidationRequest(Path chunkDirectory, Path outputDirectory, Path jarPath, int k) {
    }

    public record ChunkSummary(Path file, int sequenceCount) {
    }

    public record InputValidationResult(List<String> errors, List<ChunkSummary> orderedChunks, boolean manifestUsed) {
        public boolean isSuccessful() {
            return errors.isEmpty();
        }

        public int totalSequenceCount() {
            return orderedChunks.stream().mapToInt(ChunkSummary::sequenceCount).sum();
        }
    }

    public InputValidationResult validate(InputValidationRequest request) {
        List<String> errors = new ArrayList<>();

        if (request.k() <= 0) {
            errors.add("k must be a positive integer, but was: " + request.k());
        }

        errors.addAll(preflightValidator.validate(request.jarPath()).errors());

        List<ChunkSummary> summaries = new ArrayList<>();
        boolean manifestUsed = false;

        try {
            ChunkDiscovery.DiscoveryResult discovery = chunkDiscovery.discover(request.chunkDirectory());
            manifestUsed = discovery.manifestUsed();

            for (Path chunk : discovery.orderedChunks()) {
                try {
                    SpmfSequenceValidator.ChunkValidationResult result = sequenceValidator.validate(chunk);
                    if (!result.isValid()) {
                        for (SpmfSequenceValidator.LineIssue issue : result.issues()) {
                            errors.add(chunk.getFileName() + ":" + issue.lineNumber() + " - " + issue.reason());
                        }
                    }
                    summaries.add(new ChunkSummary(chunk, result.sequenceCount()));
                } catch (IOException e) {
                    errors.add("Failed to read chunk file " + chunk.getFileName() + ": " + e.getMessage());
                }
            }
        } catch (ChunkDiscoveryException | ManifestParseException | IOException e) {
            errors.add(e.getMessage());
        }

        validateOutputDirectory(request.outputDirectory(), errors);

        return new InputValidationResult(List.copyOf(errors), List.copyOf(summaries), manifestUsed);
    }

    private void validateOutputDirectory(Path outputDirectory, List<String> errors) {
        try {
            Files.createDirectories(outputDirectory);
            Path probe = outputDirectory.resolve(".cstks-write-test-" + System.nanoTime());
            Files.writeString(probe, "");
            Files.delete(probe);
        } catch (IOException e) {
            errors.add("Output directory is not writable: " + outputDirectory.toAbsolutePath() + " (" + e.getMessage() + ")");
        }
    }
}
