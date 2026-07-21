package com.cumulativespmftks.ui;

import com.cumulativespmftks.experiment.ChunkOutcome;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ResultsTableModelTest {

    @Test
    void addOutcome_exposesRequiredColumns() {
        ResultsTableModel model = new ResultsTableModel();
        model.addOutcome(new ChunkOutcome(1, "chunk_1.txt", 3, 3, 100, 100, 5, 42, 90, 100, 12.345,
                2, "outputs/tks_after_chunk_001.txt", ChunkOutcome.ChunkStatus.SUCCESS, null));

        assertEquals(1, model.getRowCount());
        assertEquals(9, model.getColumnCount());
        assertEquals(1, model.getValueAt(0, 0));
        assertEquals("chunk_1.txt", model.getValueAt(0, 1));
        assertEquals(3, model.getValueAt(0, 2));
        assertEquals(3L, model.getValueAt(0, 3));
        assertEquals(42L, model.getValueAt(0, 4));
        assertEquals(100L, model.getValueAt(0, 5));
        assertEquals("12.35", model.getValueAt(0, 6));
        assertEquals(2, model.getValueAt(0, 7));
        assertEquals("SUCCESS", model.getValueAt(0, 8));
    }

    @Test
    void addOutcome_failedChunk_showsDashForMemoryAndIncludesErrorInStatus() {
        ResultsTableModel model = new ResultsTableModel();
        model.addOutcome(new ChunkOutcome(1, "chunk_1.txt", 0, 0, 0, 0, 0, 0, 0, 10, 0.0, 0, null,
                ChunkOutcome.ChunkStatus.FAILED, "worker crashed"));

        assertEquals("-", model.getValueAt(0, 6));
        assertEquals("FAILED (worker crashed)", model.getValueAt(0, 8));
    }

    @Test
    void clear_removesAllRows() {
        ResultsTableModel model = new ResultsTableModel();
        model.addOutcome(new ChunkOutcome(1, "chunk_1.txt", 1, 1, 1, 1, 1, 1, 1, 1, 1.0, 1, "out",
                ChunkOutcome.ChunkStatus.SUCCESS, null));
        model.clear();
        assertEquals(0, model.getRowCount());
    }
}
