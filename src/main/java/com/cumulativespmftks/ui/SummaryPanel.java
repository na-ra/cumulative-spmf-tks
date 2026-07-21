package com.cumulativespmftks.ui;

import com.cumulativespmftks.experiment.ExperimentSummary;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import java.awt.Desktop;
import java.awt.GridLayout;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The "Summary" section (project spec section 13): totals for the whole experiment,
 * plus a button to open the run directory in the OS file browser.
 */
final class SummaryPanel extends JPanel {

    private final JLabel totalChunksLabel = new JLabel("Total chunks processed: -");
    private final JLabel cumulativeSequencesLabel = new JLabel("Total cumulative sequences: -");
    private final JLabel totalTksTimeLabel = new JLabel("Total TKS execution time: -");
    private final JLabel totalWallTimeLabel = new JLabel("Total experiment wall time: -");
    private final JLabel maxMemoryLabel = new JLabel("Maximum observed peak memory: -");
    private final JLabel outputDirectoryLabel = new JLabel("Final output directory: -");
    private final JLabel finalStatusLabel = new JLabel("Final status: -");
    private final JButton openRunDirectoryButton = new JButton("Open Run Directory");

    private Path runDirectory;

    SummaryPanel() {
        super(new GridLayout(0, 1));
        setBorder(BorderFactory.createTitledBorder("Summary"));

        add(totalChunksLabel);
        add(cumulativeSequencesLabel);
        add(totalTksTimeLabel);
        add(totalWallTimeLabel);
        add(maxMemoryLabel);
        add(outputDirectoryLabel);
        add(finalStatusLabel);
        add(openRunDirectoryButton);

        openRunDirectoryButton.setEnabled(false);
        openRunDirectoryButton.addActionListener(e -> openRunDirectory());
    }

    void update(ExperimentSummary summary) {
        totalChunksLabel.setText("Total chunks processed: " + summary.totalChunksProcessed());
        cumulativeSequencesLabel.setText("Total cumulative sequences: " + summary.cumulativeSequenceCount());
        totalTksTimeLabel.setText("Total TKS execution time: " + summary.totalTksExecutionTimeMillis() + " ms");
        totalWallTimeLabel.setText("Total experiment wall time: " + summary.totalExperimentWallTimeMillis() + " ms");
        maxMemoryLabel.setText(String.format(
                "Maximum observed peak memory (SPMF estimate): %.2f MB", summary.maxPeakMemoryMb()));
        outputDirectoryLabel.setText("Final output directory: " + summary.outputDirectory());
        finalStatusLabel.setText("Final status: " + summary.state());

        this.runDirectory = summary.outputDirectory();
        openRunDirectoryButton.setEnabled(runDirectory != null && Files.isDirectory(runDirectory));
    }

    void clear() {
        totalChunksLabel.setText("Total chunks processed: -");
        cumulativeSequencesLabel.setText("Total cumulative sequences: -");
        totalTksTimeLabel.setText("Total TKS execution time: -");
        totalWallTimeLabel.setText("Total experiment wall time: -");
        maxMemoryLabel.setText("Maximum observed peak memory: -");
        outputDirectoryLabel.setText("Final output directory: -");
        finalStatusLabel.setText("Final status: -");
        runDirectory = null;
        openRunDirectoryButton.setEnabled(false);
    }

    private void openRunDirectory() {
        if (runDirectory == null) {
            return;
        }
        if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
            JOptionPane.showMessageDialog(this,
                    "This operating system does not support opening folders from this application.\nRun directory: "
                            + runDirectory,
                    "Cannot open folder", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        try {
            Desktop.getDesktop().open(runDirectory.toFile());
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "Failed to open run directory: " + e.getMessage(),
                    "Cannot open folder", JOptionPane.WARNING_MESSAGE);
        }
    }
}
