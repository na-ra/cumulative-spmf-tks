package com.cumulativespmftks.cumulative;

import com.cumulativespmftks.cumulative.CumulativeDatabase.AppendResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CumulativeDatabaseTest {

    private static final Path SAMPLE_CHUNK_1 = Path.of("sample-data", "chunks", "chunk_1.txt");
    private static final Path SAMPLE_CHUNK_2 = Path.of("sample-data", "chunks", "chunk_2.txt");

    @Test
    void initialize_createsNewEmptyFile(@TempDir Path dir) throws IOException {
        Path cumulativeFile = dir.resolve("cumulative.spmf");
        CumulativeDatabase db = new CumulativeDatabase(cumulativeFile);

        db.initialize();

        assertTrue(Files.isRegularFile(cumulativeFile));
        assertEquals(0, Files.size(cumulativeFile));
        assertEquals(0, db.cumulativeSequenceCount());
        assertEquals(0, db.cumulativeSizeBytes());
    }

    @Test
    void initialize_refusesToReuseAnExistingFile(@TempDir Path dir) throws IOException {
        Path cumulativeFile = dir.resolve("cumulative.spmf");
        Files.writeString(cumulativeFile, "1 -1 -2\n"); // simulate leftover file from another run

        CumulativeDatabase db = new CumulativeDatabase(cumulativeFile);

        assertThrows(CumulativeAppendException.class, db::initialize);
    }

    @Test
    void appendChunk_beforeInitialize_throwsIllegalStateException(@TempDir Path dir) {
        CumulativeDatabase db = new CumulativeDatabase(dir.resolve("cumulative.spmf"));

        assertThrows(IllegalStateException.class, () -> db.appendChunk(SAMPLE_CHUNK_1));
    }

    @Test
    void appendChunk_singleChunk_tracksCountsAndPreservesContent(@TempDir Path dir) throws IOException {
        Path cumulativeFile = dir.resolve("cumulative.spmf");
        CumulativeDatabase db = new CumulativeDatabase(cumulativeFile);
        db.initialize();

        AppendResult result = db.appendChunk(SAMPLE_CHUNK_1);

        assertEquals(3, result.newSequenceCount());
        assertEquals(3, result.cumulativeSequenceCount());
        assertEquals(Files.size(SAMPLE_CHUNK_1), result.chunkSizeBytes());
        assertEquals(Files.size(cumulativeFile), result.cumulativeSizeBytes());
        assertTrue(result.appendTimeMillis() >= 0);

        List<String> cumulativeLines = Files.readAllLines(cumulativeFile, StandardCharsets.UTF_8);
        List<String> originalLines = Files.readAllLines(SAMPLE_CHUNK_1, StandardCharsets.UTF_8);
        assertEquals(originalLines, cumulativeLines, "chunk content must be preserved exactly");
    }

    @Test
    void appendChunk_twoChunks_accumulatesCountsAndInsertsNewlineBoundary(@TempDir Path dir) throws IOException {
        Path cumulativeFile = dir.resolve("cumulative.spmf");
        CumulativeDatabase db = new CumulativeDatabase(cumulativeFile);
        db.initialize();

        AppendResult first = db.appendChunk(SAMPLE_CHUNK_1);
        AppendResult second = db.appendChunk(SAMPLE_CHUNK_2);

        assertEquals(3, first.newSequenceCount());
        assertEquals(3, second.newSequenceCount());
        assertEquals(6, second.cumulativeSequenceCount());
        assertEquals(6, db.cumulativeSequenceCount());

        List<String> combined = Files.readAllLines(cumulativeFile, StandardCharsets.UTF_8);
        List<String> expected = new java.util.ArrayList<>(Files.readAllLines(SAMPLE_CHUNK_1, StandardCharsets.UTF_8));
        expected.addAll(Files.readAllLines(SAMPLE_CHUNK_2, StandardCharsets.UTF_8));
        assertEquals(expected, combined, "no blank lines or merged lines should appear at the chunk boundary");
    }

    @Test
    void appendChunk_chunkMissingTrailingNewline_stillProducesCleanBoundary(@TempDir Path dir) throws IOException {
        Path chunkA = dir.resolve("chunk_a.txt");
        Path chunkB = dir.resolve("chunk_b.txt");
        // Deliberately no trailing newline after "-2" on chunk A.
        Files.write(chunkA, "1 -1 2 -1 -2".getBytes(StandardCharsets.UTF_8));
        Files.writeString(chunkB, "3 -1 4 -1 -2\n");

        Path cumulativeFile = dir.resolve("cumulative.spmf");
        CumulativeDatabase db = new CumulativeDatabase(cumulativeFile);
        db.initialize();
        db.appendChunk(chunkA);
        db.appendChunk(chunkB);

        List<String> lines = Files.readAllLines(cumulativeFile, StandardCharsets.UTF_8);
        assertEquals(List.of("1 -1 2 -1 -2", "3 -1 4 -1 -2"), lines,
                "missing trailing newline in a chunk must not merge it with the next chunk's line");
    }

    @Test
    void appendChunk_missingChunkFile_throwsAndDoesNotChangeCumulativeState(@TempDir Path dir) throws IOException {
        Path cumulativeFile = dir.resolve("cumulative.spmf");
        CumulativeDatabase db = new CumulativeDatabase(cumulativeFile);
        db.initialize();

        assertThrows(IOException.class, () -> db.appendChunk(dir.resolve("does-not-exist.txt")));

        assertEquals(0, db.cumulativeSequenceCount());
        assertEquals(0, Files.size(cumulativeFile));
    }

    @Test
    void appendChunk_invalidChunkContent_throwsAndLeavesFileUnchanged(@TempDir Path dir) throws IOException {
        Path cumulativeFile = dir.resolve("cumulative.spmf");
        CumulativeDatabase db = new CumulativeDatabase(cumulativeFile);
        db.initialize();
        db.appendChunk(SAMPLE_CHUNK_1);
        long sizeAfterFirstAppend = Files.size(cumulativeFile);

        Path badChunk = dir.resolve("bad_chunk.txt");
        Files.writeString(badChunk, "9 -1 8 -1 UNIQUE_BAD_MARKER\n"); // missing trailing -2

        assertThrows(CumulativeAppendException.class, () -> db.appendChunk(badChunk));

        assertFalse(Files.readString(cumulativeFile).contains("UNIQUE_BAD_MARKER"),
                "invalid chunk content must never be written to the cumulative file");
        assertEquals(sizeAfterFirstAppend, Files.size(cumulativeFile), "file size must be unchanged after a failed append");
        assertEquals(3, db.cumulativeSequenceCount(), "sequence count must be unchanged after a failed append");
    }
}
