package com.cumulativespmftks.input;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Reads the optional {@code manifest.json} file from a chunk directory. Absence of
 * the file is not an error (natural numeric ordering is used instead); a manifest
 * that exists but cannot be trusted (invalid JSON, empty/missing chunk list) is
 * reported as a {@link ManifestParseException} rather than silently ignored.
 */
public final class ManifestReader {

    public static final String MANIFEST_FILE_NAME = "manifest.json";

    private final Gson gson = new Gson();

    public Optional<Manifest> readIfPresent(Path chunkDirectory) throws ManifestParseException {
        Path manifestPath = chunkDirectory.resolve(MANIFEST_FILE_NAME);
        if (!Files.isRegularFile(manifestPath)) {
            return Optional.empty();
        }

        String content;
        try {
            content = Files.readString(manifestPath, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new ManifestParseException(
                    "Failed to read " + MANIFEST_FILE_NAME + " at " + manifestPath.toAbsolutePath() + ": " + e.getMessage(), e);
        }

        Manifest manifest;
        try {
            manifest = gson.fromJson(content, Manifest.class);
        } catch (JsonSyntaxException e) {
            throw new ManifestParseException(
                    MANIFEST_FILE_NAME + " at " + manifestPath.toAbsolutePath() + " is not valid JSON: " + e.getMessage(), e);
        }

        if (manifest == null || manifest.chunks() == null || manifest.chunks().isEmpty()) {
            throw new ManifestParseException(
                    MANIFEST_FILE_NAME + " at " + manifestPath.toAbsolutePath()
                            + " is corrupted or incomplete: expected a non-empty \"chunks\" array.");
        }

        for (String name : manifest.chunks()) {
            if (name == null || name.isBlank()) {
                throw new ManifestParseException(
                        MANIFEST_FILE_NAME + " at " + manifestPath.toAbsolutePath()
                                + " contains a blank or null chunk filename entry.");
            }
        }

        return Optional.of(manifest);
    }
}
