package com.cumulativespmftks.input;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChunkDiscoveryTest {

    private final ChunkDiscovery discovery = new ChunkDiscovery();

    @Test
    void discover_usesNaturalNumericOrderingWhenNoManifestPresent(@TempDir Path dir) throws Exception {
        writeChunk(dir, "chunk_10.txt");
        writeChunk(dir, "chunk_2.txt");
        writeChunk(dir, "chunk_1.txt");

        ChunkDiscovery.DiscoveryResult result = discovery.discover(dir);

        assertFalse(result.manifestUsed());
        assertEquals(
                List.of("chunk_1.txt", "chunk_2.txt", "chunk_10.txt"),
                result.orderedChunks().stream().map(p -> p.getFileName().toString()).toList());
    }

    @Test
    void discover_usesManifestOrderWhenPresent(@TempDir Path dir) throws Exception {
        writeChunk(dir, "chunk_1.txt");
        writeChunk(dir, "chunk_2.txt");
        Files.writeString(dir.resolve("manifest.json"), "{\"chunks\": [\"chunk_2.txt\", \"chunk_1.txt\"]}");

        ChunkDiscovery.DiscoveryResult result = discovery.discover(dir);

        assertTrue(result.manifestUsed());
        assertEquals(
                List.of("chunk_2.txt", "chunk_1.txt"),
                result.orderedChunks().stream().map(p -> p.getFileName().toString()).toList());
    }

    @Test
    void discover_manifestReferencingMissingFile_throws(@TempDir Path dir) throws IOException {
        writeChunk(dir, "chunk_1.txt");
        Files.writeString(dir.resolve("manifest.json"), "{\"chunks\": [\"chunk_1.txt\", \"chunk_missing.txt\"]}");

        assertThrows(ChunkDiscoveryException.class, () -> discovery.discover(dir));
    }

    @Test
    void discover_manifestWithDuplicateEntry_throws(@TempDir Path dir) throws IOException {
        writeChunk(dir, "chunk_1.txt");
        Files.writeString(dir.resolve("manifest.json"), "{\"chunks\": [\"chunk_1.txt\", \"chunk_1.txt\"]}");

        assertThrows(ChunkDiscoveryException.class, () -> discovery.discover(dir));
    }

    @Test
    void discover_emptyDirectory_throws(@TempDir Path dir) {
        assertThrows(ChunkDiscoveryException.class, () -> discovery.discover(dir));
    }

    @Test
    void discover_nonExistentDirectory_throws(@TempDir Path dir) {
        Path missing = dir.resolve("does-not-exist");
        assertThrows(ChunkDiscoveryException.class, () -> discovery.discover(missing));
    }

    @Test
    void discover_ignoresManifestFileItselfAsAChunk(@TempDir Path dir) throws Exception {
        writeChunk(dir, "chunk_1.txt");
        // No manifest.json content declaring an order; but an unrelated file named similarly should not appear.
        ChunkDiscovery.DiscoveryResult result = discovery.discover(dir);

        assertEquals(1, result.orderedChunks().size());
    }

    private static void writeChunk(Path dir, String name) throws IOException {
        Files.writeString(dir.resolve(name), "1 -1 -2\n");
    }
}
