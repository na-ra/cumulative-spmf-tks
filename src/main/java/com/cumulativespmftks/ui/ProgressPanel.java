package com.cumulativespmftks.ui;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * The "Progress" section (project spec section 13): current chunk, completed/total,
 * a progress bar, current status, and a scrollable log area.
 */
final class ProgressPanel extends JPanel {

    private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final JLabel currentChunkLabel = new JLabel("Current chunk: -");
    private final JLabel statusLabel = new JLabel("Status: Not started");
    private final JProgressBar progressBar = new JProgressBar(0, 1);
    private final JTextArea logArea = new JTextArea();

    ProgressPanel() {
        super(new BorderLayout(4, 4));
        setBorder(BorderFactory.createTitledBorder("Progress"));

        JPanel top = new JPanel(new BorderLayout(4, 4));
        JPanel labels = new JPanel(new java.awt.GridLayout(2, 1));
        labels.add(currentChunkLabel);
        labels.add(statusLabel);
        top.add(labels, BorderLayout.NORTH);
        progressBar.setStringPainted(true);
        top.add(progressBar, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);

        logArea.setEditable(false);
        logArea.setLineWrap(true);
        logArea.setWrapStyleWord(true);
        JScrollPane logScroll = new JScrollPane(logArea);
        logScroll.setPreferredSize(new Dimension(600, 200));
        add(logScroll, BorderLayout.CENTER);
    }

    void setCurrentChunk(int chunkIndex, int totalChunks, String chunkFileName) {
        currentChunkLabel.setText("Current chunk: " + chunkFileName + " (" + chunkIndex + " / " + totalChunks + ")");
    }

    void setProgress(int completed, int total) {
        progressBar.setMaximum(Math.max(total, 1));
        progressBar.setValue(completed);
        progressBar.setString(completed + " / " + total + " chunks completed");
    }

    void setStatus(String status) {
        statusLabel.setText("Status: " + status);
    }

    void appendLog(String message) {
        String timestamp = LocalTime.now().format(TIMESTAMP_FORMAT);
        logArea.append("[" + timestamp + "] " + message + "\n");
        logArea.setCaretPosition(logArea.getDocument().getLength());
    }

    void clear() {
        currentChunkLabel.setText("Current chunk: -");
        statusLabel.setText("Status: Not started");
        progressBar.setMaximum(1);
        progressBar.setValue(0);
        progressBar.setString("");
        logArea.setText("");
    }
}
