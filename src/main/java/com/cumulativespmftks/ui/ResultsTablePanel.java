package com.cumulativespmftks.ui;

import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import java.awt.BorderLayout;
import java.awt.Dimension;

/** Wraps the {@link ResultsTableModel} in a scrollable {@link JTable}. */
final class ResultsTablePanel extends JPanel {

    private final ResultsTableModel tableModel = new ResultsTableModel();

    ResultsTablePanel() {
        super(new BorderLayout());
        setBorder(BorderFactory.createTitledBorder("Per-Chunk Results"));

        JTable table = new JTable(tableModel);
        table.setFillsViewportHeight(true);
        JScrollPane scrollPane = new JScrollPane(table);
        scrollPane.setPreferredSize(new Dimension(900, 200));
        add(scrollPane, BorderLayout.CENTER);
    }

    ResultsTableModel tableModel() {
        return tableModel;
    }
}
