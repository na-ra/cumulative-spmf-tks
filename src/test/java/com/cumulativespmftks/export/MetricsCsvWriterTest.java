package com.cumulativespmftks.export;

import com.cumulativespmftks.experiment.ChunkOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MetricsCsvWriterTest {

    @Test
    void appendRow_writesStableHeaderThenUtf8Rows(@TempDir Path tempDir) throws Exception {
        Path csv = tempDir.resolve("metrics.csv");
        MetricsCsvWriter writer = new MetricsCsvWriter(csv);

        writer.appendRow(new ChunkOutcome(1, "chunk_1.txt", 3, 3, 10, 10, 1, 2, 3, 4, 1.5, 2,
                "outputs/tks_after_chunk_001.txt", ChunkOutcome.ChunkStatus.SUCCESS, null));
        writer.appendRow(new ChunkOutcome(2, "chunk,with,\"quotes\".txt", 3, 6, 10, 20, 1, 2, 3, 4, 2.0, 2,
                null, ChunkOutcome.ChunkStatus.FAILED, "boom, really"));

        List<String> lines = Files.readAllLines(csv, StandardCharsets.UTF_8);
        assertEquals(3, lines.size());
        assertEquals(MetricsCsvWriter.HEADER, lines.get(0));
        assertTrue(lines.get(1).startsWith("1,chunk_1.txt,3,3,"));
        assertTrue(lines.get(2).contains("\"chunk,with,\"\"quotes\"\".txt\""));
        assertTrue(lines.get(2).contains("\"boom, really\""));
    }

    @Test
    void escape_quotesOnlyWhenNeeded() {
        assertEquals("plain", MetricsCsvWriter.escape("plain"));
        assertEquals("\"a,b\"", MetricsCsvWriter.escape("a,b"));
        assertEquals("\"a\"\"b\"", MetricsCsvWriter.escape("a\"b"));
        assertEquals("", MetricsCsvWriter.escape(null));
    }
}
