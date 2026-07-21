package com.cumulativespmftks.input;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChunkOrderingTest {

    @Test
    void naturalNumericComparator_ordersChunk2BeforeChunk10(@TempDir Path dir) throws IOException {
        Path chunk2 = createFile(dir, "chunk_2.txt");
        Path chunk10 = createFile(dir, "chunk_10.txt");
        Path chunk1 = createFile(dir, "chunk_1.txt");

        List<Path> sorted = List.of(chunk10, chunk2, chunk1).stream()
                .sorted(ChunkOrdering.naturalNumericComparator())
                .toList();

        assertEquals(List.of(chunk1, chunk2, chunk10), sorted);
    }

    @Test
    void naturalNumericComparator_handlesZeroPaddedNames(@TempDir Path dir) throws IOException {
        Path c1 = createFile(dir, "chunk_001.txt");
        Path c2 = createFile(dir, "chunk_002.txt");
        Path c20 = createFile(dir, "chunk_020.txt");

        List<Path> sorted = List.of(c20, c1, c2).stream()
                .sorted(ChunkOrdering.naturalNumericComparator())
                .toList();

        assertEquals(List.of(c1, c2, c20), sorted);
    }

    @Test
    void naturalNumericComparator_fallsBackToLexicographicForNonNumericNames(@TempDir Path dir) throws IOException {
        Path a = createFile(dir, "alpha.txt");
        Path b = createFile(dir, "beta.txt");

        List<Path> sorted = List.of(b, a).stream()
                .sorted(ChunkOrdering.naturalNumericComparator())
                .toList();

        assertEquals(List.of(a, b), sorted);
    }

    @Test
    void compareNatural_treatsEqualNumericValueWithDifferentPaddingAsDistinctButOrdered() {
        // Same numeric value, different textual representation: must be a stable, deterministic order.
        int cmp = ChunkOrdering.compareNatural("chunk_1.txt", "chunk_01.txt");
        assertEquals(true, cmp < 0, "shorter numeral form should sort first when values are equal");
    }

    private static Path createFile(Path dir, String name) throws IOException {
        Path p = dir.resolve(name);
        Files.writeString(p, "1 -1 -2\n");
        return p;
    }
}
