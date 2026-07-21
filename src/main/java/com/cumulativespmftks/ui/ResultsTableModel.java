package com.cumulativespmftks.ui;

import com.cumulativespmftks.experiment.ChunkOutcome;

import javax.swing.table.AbstractTableModel;
import java.util.ArrayList;
import java.util.List;

/**
 * Backs the per-chunk results table (project spec section 13): Index, Chunk, New
 * sequences, Cumulative sequences, TKS time, End-to-end time, Peak memory, Pattern
 * count, Status.
 *
 * <p>Not thread-safe by itself; callers (see {@link ExperimentUiController}) must
 * only mutate it on the Swing Event Dispatch Thread.
 */
final class ResultsTableModel extends AbstractTableModel {

    private static final String[] COLUMNS = {
            "Index", "Chunk", "New Sequences", "Cumulative Sequences", "TKS Time (ms)", "End-to-End Time (ms)",
            "Peak Memory (MB)", "Pattern Count", "Status"
    };

    private final List<ChunkOutcome> rows = new ArrayList<>();

    @Override
    public int getRowCount() {
        return rows.size();
    }

    @Override
    public int getColumnCount() {
        return COLUMNS.length;
    }

    @Override
    public String getColumnName(int column) {
        return COLUMNS[column];
    }

    @Override
    public Object getValueAt(int rowIndex, int columnIndex) {
        ChunkOutcome outcome = rows.get(rowIndex);
        return switch (columnIndex) {
            case 0 -> outcome.chunkIndex();
            case 1 -> outcome.chunkFileName();
            case 2 -> outcome.newSequenceCount();
            case 3 -> outcome.cumulativeSequenceCount();
            case 4 -> outcome.tksExecutionTimeMillis();
            case 5 -> outcome.endToEndTimeMillis();
            case 6 -> outcome.status() == ChunkOutcome.ChunkStatus.SUCCESS
                    ? String.format("%.2f", outcome.peakMemoryMb()) : "-";
            case 7 -> outcome.patternCount();
            case 8 -> outcome.status() + (outcome.errorMessage() != null ? " (" + outcome.errorMessage() + ")" : "");
            default -> throw new IllegalArgumentException("Unknown column index: " + columnIndex);
        };
    }

    void addOutcome(ChunkOutcome outcome) {
        rows.add(outcome);
        int index = rows.size() - 1;
        fireTableRowsInserted(index, index);
    }

    void clear() {
        int previousSize = rows.size();
        rows.clear();
        if (previousSize > 0) {
            fireTableRowsDeleted(0, previousSize - 1);
        }
    }
}
