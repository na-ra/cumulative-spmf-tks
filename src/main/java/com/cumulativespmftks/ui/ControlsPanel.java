package com.cumulativespmftks.ui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JPanel;
import java.awt.FlowLayout;

/**
 * The "Controls" section (project spec section 13/14): Validate, Run Next Chunk,
 * Run All, Cancel, and Reset. Purely a view - {@link ExperimentUiController} wires
 * up the actual behavior and enables/disables buttons via {@link #setState}.
 */
final class ControlsPanel extends JPanel {

    private final JButton validateButton = new JButton("Validate");
    private final JButton runNextChunkButton = new JButton("Run Next Chunk");
    private final JButton runAllButton = new JButton("Run All");
    private final JButton cancelButton = new JButton("Cancel");
    private final JButton resetButton = new JButton("Reset");

    ControlsPanel() {
        super(new FlowLayout(FlowLayout.LEFT));
        setBorder(BorderFactory.createTitledBorder("Controls"));
        add(validateButton);
        add(runNextChunkButton);
        add(runAllButton);
        add(cancelButton);
        add(resetButton);

        setState(true, false, false, false, true);
    }

    JButton validateButton() {
        return validateButton;
    }

    JButton runNextChunkButton() {
        return runNextChunkButton;
    }

    JButton runAllButton() {
        return runAllButton;
    }

    JButton cancelButton() {
        return cancelButton;
    }

    JButton resetButton() {
        return resetButton;
    }

    void setState(boolean validateEnabled, boolean runNextEnabled, boolean runAllEnabled, boolean cancelEnabled,
            boolean resetEnabled) {
        validateButton.setEnabled(validateEnabled);
        runNextChunkButton.setEnabled(runNextEnabled);
        runAllButton.setEnabled(runAllEnabled);
        cancelButton.setEnabled(cancelEnabled);
        resetButton.setEnabled(resetEnabled);
    }
}
