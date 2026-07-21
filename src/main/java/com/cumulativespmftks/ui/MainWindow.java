package com.cumulativespmftks.ui;

import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Path;

/**
 * Top-level application window (project spec section 13). Assembles the
 * configuration, controls, progress, results-table, and summary sections, and
 * wires them together through {@link ExperimentUiController}.
 */
public final class MainWindow extends JFrame {

    private final ExperimentUiController controller;

    public MainWindow(Path defaultJarPath) {
        super("Cumulative SPMF-TKS");
        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);

        ConfigurationPanel configurationPanel = new ConfigurationPanel();
        if (defaultJarPath != null) {
            configurationPanel.setJarPath(defaultJarPath);
        }
        ControlsPanel controlsPanel = new ControlsPanel();
        ProgressPanel progressPanel = new ProgressPanel();
        ResultsTablePanel resultsTablePanel = new ResultsTablePanel();
        SummaryPanel summaryPanel = new SummaryPanel();

        JPanel top = new JPanel(new BorderLayout());
        top.add(configurationPanel, BorderLayout.CENTER);
        top.add(controlsPanel, BorderLayout.SOUTH);

        JPanel center = new JPanel(new BorderLayout(0, 6));
        center.add(progressPanel, BorderLayout.NORTH);
        center.add(resultsTablePanel, BorderLayout.CENTER);

        JPanel content = new JPanel(new BorderLayout(6, 6));
        content.setBorder(javax.swing.BorderFactory.createEmptyBorder(8, 8, 8, 8));
        content.add(top, BorderLayout.NORTH);
        content.add(center, BorderLayout.CENTER);
        content.add(summaryPanel, BorderLayout.SOUTH);
        setContentPane(content);

        this.controller = new ExperimentUiController(
                this, configurationPanel, controlsPanel, progressPanel, resultsTablePanel.tableModel(), summaryPanel);
        controller.attach();

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                controller.shutdown();
                dispose();
            }
        });

        setMinimumSize(new Dimension(950, 780));
        pack();
        setLocationRelativeTo(null);
    }
}
