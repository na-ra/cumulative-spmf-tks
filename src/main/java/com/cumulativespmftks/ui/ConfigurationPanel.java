package com.cumulativespmftks.ui;

import com.cumulativespmftks.experiment.TksParameters;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.Component;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.File;
import java.nio.file.Path;

/**
 * The "Configuration" section of the UI (project spec section 13): SPMF jar path,
 * chunk-directory selector, output-directory selector, {@code k}, optional advanced
 * TKS settings, and the JVM max-heap setting used for every worker process.
 *
 * <p>This class is a pure view: it does not itself validate or run anything - see
 * {@link ExperimentUiController}.
 */
final class ConfigurationPanel extends JPanel {

    private final JTextField jarPathField = new JTextField("libs/spmf.jar");
    private final JTextField chunkDirectoryField = new JTextField("sample-data/chunks");
    private final JTextField outputDirectoryField = new JTextField("runs");
    private final JSpinner kSpinner = new JSpinner(new SpinnerNumberModel(2, 1, Integer.MAX_VALUE, 1));

    private final JCheckBox minLengthEnabled = new JCheckBox("Minimum pattern length");
    private final JSpinner minLengthSpinner = new JSpinner(new SpinnerNumberModel(1, 1, Integer.MAX_VALUE, 1));
    private final JCheckBox maxLengthEnabled = new JCheckBox("Maximum pattern length");
    private final JSpinner maxLengthSpinner = new JSpinner(new SpinnerNumberModel(10, 1, Integer.MAX_VALUE, 1));
    private final JCheckBox maxGapEnabled = new JCheckBox("Maximum gap");
    private final JSpinner maxGapSpinner = new JSpinner(new SpinnerNumberModel(1, 1, Integer.MAX_VALUE, 1));
    private final JCheckBox showSequenceIdentifiers = new JCheckBox("Show sequence identifiers in output");

    private final JTextField jvmMaxHeapField = new JTextField("512m");

    private final JButton browseJarButton = new JButton("Browse...");
    private final JButton browseChunkDirectoryButton = new JButton("Browse...");
    private final JButton browseOutputDirectoryButton = new JButton("Browse...");

    ConfigurationPanel() {
        super(new GridBagLayout());
        setBorder(BorderFactory.createTitledBorder("Configuration"));

        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(3, 4, 3, 4);
        c.fill = GridBagConstraints.HORIZONTAL;
        int row = 0;

        browseJarButton.addActionListener(e -> browseForJarFile());
        browseChunkDirectoryButton.addActionListener(e -> browseForDirectory(chunkDirectoryField));
        browseOutputDirectoryButton.addActionListener(e -> browseForDirectory(outputDirectoryField));

        row = addPathRow(c, row, "SPMF JAR path:", jarPathField, browseJarButton);
        row = addPathRow(c, row, "Chunk directory:", chunkDirectoryField, browseChunkDirectoryButton);
        row = addPathRow(c, row, "Output (runs) directory:", outputDirectoryField, browseOutputDirectoryButton);
        row = addRow(c, row, "k (Top-K):", kSpinner);

        row = addSectionLabel(c, row, "Advanced TKS parameters (optional - leave unchecked to use SPMF defaults)");
        row = addCheckboxWithSpinner(c, row, minLengthEnabled, minLengthSpinner);
        row = addCheckboxWithSpinner(c, row, maxLengthEnabled, maxLengthSpinner);
        row = addCheckboxWithSpinner(c, row, maxGapEnabled, maxGapSpinner);
        row = addFullWidthRow(c, row, showSequenceIdentifiers);

        row = addSectionLabel(c, row, "Worker JVM settings (identical for every chunk in an experiment)");
        addRow(c, row, "Max heap (e.g. 512m, 1g):", jvmMaxHeapField);

        minLengthSpinner.setEnabled(false);
        maxLengthSpinner.setEnabled(false);
        maxGapSpinner.setEnabled(false);
        minLengthEnabled.addActionListener(e -> minLengthSpinner.setEnabled(minLengthEnabled.isSelected()));
        maxLengthEnabled.addActionListener(e -> maxLengthSpinner.setEnabled(maxLengthEnabled.isSelected()));
        maxGapEnabled.addActionListener(e -> maxGapSpinner.setEnabled(maxGapEnabled.isSelected()));
    }

    private int addPathRow(GridBagConstraints c, int row, String label, JTextField field, JButton browseButton) {
        c.gridx = 0;
        c.gridy = row;
        c.weightx = 0;
        add(new JLabel(label), c);

        c.gridx = 1;
        c.weightx = 1;
        add(field, c);

        c.gridx = 2;
        c.weightx = 0;
        add(browseButton, c);

        return row + 1;
    }

    private int addRow(GridBagConstraints c, int row, String label, Component field) {
        c.gridx = 0;
        c.gridy = row;
        c.weightx = 0;
        add(new JLabel(label), c);

        c.gridx = 1;
        c.gridwidth = 2;
        c.weightx = 1;
        add(field, c);
        c.gridwidth = 1;

        return row + 1;
    }

    private int addFullWidthRow(GridBagConstraints c, int row, Component field) {
        c.gridx = 1;
        c.gridy = row;
        c.gridwidth = 2;
        add(field, c);
        c.gridwidth = 1;
        return row + 1;
    }

    private int addSectionLabel(GridBagConstraints c, int row, String text) {
        c.gridx = 0;
        c.gridy = row;
        c.gridwidth = 3;
        JLabel label = new JLabel(text);
        label.setFont(label.getFont().deriveFont(java.awt.Font.ITALIC));
        add(label, c);
        c.gridwidth = 1;
        return row + 1;
    }

    private int addCheckboxWithSpinner(GridBagConstraints c, int row, JCheckBox checkBox, JSpinner spinner) {
        c.gridx = 0;
        c.gridy = row;
        c.gridwidth = 2;
        add(checkBox, c);
        c.gridwidth = 1;

        c.gridx = 2;
        add(spinner, c);
        return row + 1;
    }

    private void browseForJarFile() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("JAR files", "jar"));
        if (!jarPathField.getText().isBlank()) {
            chooser.setSelectedFile(new File(jarPathField.getText()));
        }
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            jarPathField.setText(chooser.getSelectedFile().getPath());
        }
    }

    private void browseForDirectory(JTextField target) {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (!target.getText().isBlank()) {
            chooser.setCurrentDirectory(new File(target.getText()));
        }
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            target.setText(chooser.getSelectedFile().getPath());
        }
    }

    Path getJarPath() {
        return Path.of(jarPathField.getText().trim());
    }

    void setJarPath(Path jarPath) {
        jarPathField.setText(jarPath.toString());
    }

    Path getChunkDirectory() {
        return Path.of(chunkDirectoryField.getText().trim());
    }

    /** Package-visible so UI controller tests can set paths without driving a file chooser. */
    void setChunkDirectoryForTest(Path chunkDirectory) {
        chunkDirectoryField.setText(chunkDirectory.toString());
    }

    Path getOutputBaseDirectory() {
        return Path.of(outputDirectoryField.getText().trim());
    }

    /** Package-visible so UI controller tests can set paths without driving a file chooser. */
    void setOutputBaseDirectoryForTest(Path outputBaseDirectory) {
        outputDirectoryField.setText(outputBaseDirectory.toString());
    }

    int getK() {
        return (Integer) kSpinner.getValue();
    }

    TksParameters getTksParameters() {
        return new TksParameters(
                minLengthEnabled.isSelected() ? (Integer) minLengthSpinner.getValue() : null,
                maxLengthEnabled.isSelected() ? (Integer) maxLengthSpinner.getValue() : null,
                maxGapEnabled.isSelected() ? (Integer) maxGapSpinner.getValue() : null,
                showSequenceIdentifiers.isSelected() ? Boolean.TRUE : null);
    }

    /** Raw JVM max-heap value (e.g. {@code "512m"}), or blank if the user wants the JVM default. */
    String getJvmMaxHeap() {
        return jvmMaxHeapField.getText().trim();
    }

    void setLocked(boolean locked) {
        boolean enabled = !locked;
        jarPathField.setEnabled(enabled);
        chunkDirectoryField.setEnabled(enabled);
        outputDirectoryField.setEnabled(enabled);
        browseJarButton.setEnabled(enabled);
        browseChunkDirectoryButton.setEnabled(enabled);
        browseOutputDirectoryButton.setEnabled(enabled);
        kSpinner.setEnabled(enabled);
        minLengthEnabled.setEnabled(enabled);
        maxLengthEnabled.setEnabled(enabled);
        maxGapEnabled.setEnabled(enabled);
        showSequenceIdentifiers.setEnabled(enabled);
        jvmMaxHeapField.setEnabled(enabled);
        minLengthSpinner.setEnabled(enabled && minLengthEnabled.isSelected());
        maxLengthSpinner.setEnabled(enabled && maxLengthEnabled.isSelected());
        maxGapSpinner.setEnabled(enabled && maxGapEnabled.isSelected());
    }
}
