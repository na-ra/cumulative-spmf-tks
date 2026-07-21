package com.cumulativespmftks.ui;

import javax.swing.JOptionPane;
import java.awt.Component;

/**
 * Thin seam around {@link JOptionPane} so {@link ExperimentUiController} can be
 * exercised in automated tests without a real modal dialog blocking the Event
 * Dispatch Thread until a human dismisses it.
 */
interface DialogPresenter {

    void showError(String message, String title);

    void showWarning(String message, String title);

    boolean confirmYesNo(String message, String title);

    static DialogPresenter forComponent(Component parent) {
        return new DialogPresenter() {
            @Override
            public void showError(String message, String title) {
                JOptionPane.showMessageDialog(parent, message, title, JOptionPane.ERROR_MESSAGE);
            }

            @Override
            public void showWarning(String message, String title) {
                JOptionPane.showMessageDialog(parent, message, title, JOptionPane.WARNING_MESSAGE);
            }

            @Override
            public boolean confirmYesNo(String message, String title) {
                int choice = JOptionPane.showConfirmDialog(parent, message, title, JOptionPane.YES_NO_OPTION,
                        JOptionPane.WARNING_MESSAGE);
                return choice == JOptionPane.YES_OPTION;
            }
        };
    }
}
