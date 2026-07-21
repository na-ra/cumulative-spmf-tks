package com.cumulativespmftks.input;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ManifestReaderTest {

    private final ManifestReader reader = new ManifestReader();

    @Test
    void readIfPresent_returnsEmptyWhenManifestFileDoesNotExist(@TempDir Path dir) throws Exception {
        Optional<Manifest> result = reader.readIfPresent(dir);
        assertTrue(result.isEmpty());
    }

    @Test
    void readIfPresent_parsesValidManifest(@TempDir Path dir) throws Exception {
        writeManifest(dir, "{\"chunks\": [\"chunk_002.txt\", \"chunk_001.txt\"]}");

        Optional<Manifest> result = reader.readIfPresent(dir);

        assertTrue(result.isPresent());
        assertEquals(2, result.get().chunks().size());
        assertEquals("chunk_002.txt", result.get().chunks().get(0));
    }

    @Test
    void readIfPresent_corruptedJson_throwsManifestParseException(@TempDir Path dir) throws IOException {
        writeManifest(dir, "{ this is not valid json ");

        assertThrows(ManifestParseException.class, () -> reader.readIfPresent(dir));
    }

    @Test
    void readIfPresent_emptyChunksArray_throwsManifestParseException(@TempDir Path dir) throws IOException {
        writeManifest(dir, "{\"chunks\": []}");

        assertThrows(ManifestParseException.class, () -> reader.readIfPresent(dir));
    }

    @Test
    void readIfPresent_missingChunksField_throwsManifestParseException(@TempDir Path dir) throws IOException {
        writeManifest(dir, "{}");

        assertThrows(ManifestParseException.class, () -> reader.readIfPresent(dir));
    }

    @Test
    void readIfPresent_blankChunkEntry_throwsManifestParseException(@TempDir Path dir) throws IOException {
        writeManifest(dir, "{\"chunks\": [\"chunk_001.txt\", \"  \"]}");

        assertThrows(ManifestParseException.class, () -> reader.readIfPresent(dir));
    }

    private static void writeManifest(Path dir, String content) throws IOException {
        Files.writeString(dir.resolve(ManifestReader.MANIFEST_FILE_NAME), content);
    }
}
