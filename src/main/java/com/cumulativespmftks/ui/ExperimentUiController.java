package com.cumulativespmftks.ui;

import com.cumulativespmftks.cumulative.RunDirectory;
import com.cumulativespmftks.experiment.ChunkOutcome;
import com.cumulativespmftks.experiment.ExperimentConfig;
import com.cumulativespmftks.experiment.ExperimentListener;
import com.cumulativespmftks.experiment.ExperimentRunner;
import com.cumulativespmftks.experiment.ExperimentState;
import com.cumulativespmftks.validation.InputValidator;

import javax.swing.SwingUtilities;
import java.awt.Component;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Mediates between the view panels and {@link ExperimentRunner}.
 *
 * <p>Appending, TKS execution, and process waiting all happen on a single dedicated
 * background thread - never on the Swing Event Dispatch Thread (project spec
 * section 13). Every callback from that background thread hops back to the EDT via
 * {@link SwingUtilities#invokeLater} before touching any Swing component.
 *
 * <p>Chunks are only ever submitted to the single-threaded executor one task at a
 * time; {@link #taskInProgress} plus the disabled Run Next/Run All/Reset buttons
 * while it is {@code true} prevent a second {@code runNextChunk()}/{@code runAll()}
 * call from ever overlapping with one already in flight. {@code cancel()} is the
 * one operation intentionally invoked directly from the EDT, since it must reach
 * the runner while the background thread may still be blocked inside it.
 */
final class ExperimentUiController {

    private final DialogPresenter dialogPresenter;
    private final ConfigurationPanel configurationPanel;
    private final ControlsPanel controlsPanel;
    private final ProgressPanel progressPanel;
    private final ResultsTableModel resultsTableModel;
    private final SummaryPanel summaryPanel;

    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "cstks-experiment-worker");
        thread.setDaemon(true);
        return thread;
    });

    private final ExperimentListener listener = new UiExperimentListener();

    private volatile ExperimentRunner runner;
    private volatile InputValidator.InputValidationResult validationResult;
    private volatile boolean taskInProgress;

    ExperimentUiController(Component dialogParent, ConfigurationPanel configurationPanel,
            ControlsPanel controlsPanel, ProgressPanel progressPanel, ResultsTableModel resultsTableModel,
            SummaryPanel summaryPanel) {
        this(DialogPresenter.forComponent(dialogParent), configurationPanel, controlsPanel, progressPanel,
                resultsTableModel, summaryPanel);
    }

    /** Package-visible so tests can inject a non-blocking {@link DialogPresenter}. */
    ExperimentUiController(DialogPresenter dialogPresenter, ConfigurationPanel configurationPanel,
            ControlsPanel controlsPanel, ProgressPanel progressPanel, ResultsTableModel resultsTableModel,
            SummaryPanel summaryPanel) {
        this.dialogPresenter = dialogPresenter;
        this.configurationPanel = configurationPanel;
        this.controlsPanel = controlsPanel;
        this.progressPanel = progressPanel;
        this.resultsTableModel = resultsTableModel;
        this.summaryPanel = summaryPanel;
    }

    void attach() {
        controlsPanel.validateButton().addActionListener(e -> onValidateClicked());
        controlsPanel.runNextChunkButton().addActionListener(e -> onRunNextChunkClicked());
        controlsPanel.runAllButton().addActionListener(e -> onRunAllClicked());
        controlsPanel.cancelButton().addActionListener(e -> onCancelClicked());
        controlsPanel.resetButton().addActionListener(e -> onResetClicked());
    }

    void shutdown() {
        if (runner != null) {
            runner.cancel();
        }
        executor.shutdownNow();
        try {
            executor.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    private void onValidateClicked() {
        Path jarPath = configurationPanel.getJarPath();
        Path chunkDirectory = configurationPanel.getChunkDirectory();
        Path outputBaseDirectory = configurationPanel.getOutputBaseDirectory();
        int k = configurationPanel.getK();

        controlsPanel.setState(false, false, false, false, false);
        progressPanel.setStatus("Validating");
        progressPanel.appendLog("Validating configuration...");

        executor.submit(() -> {
            InputValidator.InputValidationRequest request =
                    new InputValidator.InputValidationRequest(chunkDirectory, outputBaseDirectory, jarPath, k);
            InputValidator.InputValidationResult result = new InputValidator().validate(request);
            SwingUtilities.invokeLater(() -> handleValidationResult(result));
        });
    }

    private void handleValidationResult(InputValidator.InputValidationResult result) {
        if (!result.isSuccessful()) {
            progressPanel.appendLog("Validation FAILED with " + result.errors().size() + " error(s):");
            for (String error : result.errors()) {
                progressPanel.appendLog("  - " + error);
            }
            progressPanel.setStatus("Validation failed");
            validationResult = null;
            controlsPanel.setState(true, false, false, false, true);
            dialogPresenter.showError(
                    "Validation failed with " + result.errors().size() + " error(s). See the log for details.",
                    "Validation failed");
            return;
        }

        validationResult = result;
        // Lock configuration once validated so Run Next/Run All use exactly what was checked;
        // Reset unlocks it again for a new experiment.
        configurationPanel.setLocked(true);
        progressPanel.appendLog("Validation succeeded: " + result.orderedChunks().size() + " chunk(s), "
                + result.totalSequenceCount() + " total sequence(s) ("
                + (result.manifestUsed() ? "manifest order" : "natural numeric order") + ").");
        progressPanel.setStatus("Validated - ready");
        controlsPanel.setState(true, true, true, false, true);
    }

    private void onRunNextChunkClicked() {
        if (!ensureRunnerReady()) {
            return;
        }
        beginBackgroundTask();
        executor.submit(() -> {
            try {
                runner.runNextChunk();
            } catch (RuntimeException e) {
                SwingUtilities.invokeLater(() -> progressPanel.appendLog("ERROR: " + e.getMessage()));
            } finally {
                SwingUtilities.invokeLater(this::finishBackgroundTask);
            }
        });
    }

    private void onRunAllClicked() {
        if (!ensureRunnerReady()) {
            return;
        }
        beginBackgroundTask();
        executor.submit(() -> {
            try {
                runner.runAll();
            } catch (RuntimeException e) {
                SwingUtilities.invokeLater(() -> progressPanel.appendLog("ERROR: " + e.getMessage()));
            } finally {
                SwingUtilities.invokeLater(this::finishBackgroundTask);
            }
        });
    }

    private void onCancelClicked() {
        if (runner != null) {
            progressPanel.appendLog("Cancellation requested by user.");
            runner.cancel();
        }
    }

    private void onResetClicked() {
        if (runner != null && !runner.state().isTerminal()) {
            boolean confirmed = dialogPresenter.confirmYesNo(
                    "This experiment has not finished (some chunks remain). Resetting will abandon it; "
                            + "outputs and metrics already produced on disk are kept. Continue?",
                    "Reset experiment");
            if (!confirmed) {
                return;
            }
        }

        runner = null;
        validationResult = null;
        resultsTableModel.clear();
        progressPanel.clear();
        summaryPanel.clear();
        configurationPanel.setLocked(false);
        controlsPanel.setState(true, false, false, false, true);
        progressPanel.appendLog("Experiment reset. Ready for a new run.");
    }

    /** Only ever called while {@link #taskInProgress} is {@code false}, so no runner mutation races here. */
    private boolean ensureRunnerReady() {
        if (validationResult == null) {
            dialogPresenter.showWarning("Please click Validate first.", "Not validated");
            return false;
        }

        if (runner == null) {
            try {
                RunDirectory runDirectory = RunDirectory.createNew(configurationPanel.getOutputBaseDirectory());
                ExperimentConfig config = ExperimentConfig.fromValidatedChunks(validationResult.orderedChunks(),
                        configurationPanel.getJarPath(), configurationPanel.getOutputBaseDirectory(),
                        configurationPanel.getK(), configurationPanel.getTksParameters(), buildJvmArguments());
                runner = new ExperimentRunner(config, runDirectory, listener);
                resultsTableModel.clear();
                progressPanel.setProgress(0, config.orderedChunks().size());
                progressPanel.appendLog("Created run directory: " + runDirectory.root());
            } catch (IOException e) {
                dialogPresenter.showError("Failed to create run directory: " + e.getMessage(), "Error");
                return false;
            }
        }
        return true;
    }

    private List<String> buildJvmArguments() {
        String heap = configurationPanel.getJvmMaxHeap();
        return heap.isBlank() ? List.of() : List.of("-Xmx" + heap);
    }

    private void beginBackgroundTask() {
        taskInProgress = true;
        configurationPanel.setLocked(true);
        controlsPanel.setState(false, false, false, true, false);
    }

    /** Runs on the EDT once a submitted runNextChunk/runAll task has fully returned. */
    private void finishBackgroundTask() {
        taskInProgress = false;
        if (runner == null) {
            return;
        }

        ExperimentState state = runner.state();
        boolean canRun = state.canRun();
        controlsPanel.setState(false, canRun, canRun, false, true);

        if (state.isTerminal()) {
            summaryPanel.update(runner.summary());
            switch (state) {
                case COMPLETED -> progressPanel.appendLog("Experiment completed successfully.");
                case CANCELLED -> progressPanel.appendLog("Experiment cancelled.");
                case FAILED -> {
                    progressPanel.appendLog("Experiment stopped: a chunk failed.");
                    dialogPresenter.showError(
                            "The experiment stopped because a chunk failed. See the log for details.",
                            "Experiment failed");
                }
                default -> { /* READY/RUNNING/PAUSED are not terminal; unreachable here. */ }
            }
        }
    }

    /** Forwards {@link ExperimentRunner} progress callbacks to the view, always via the EDT. */
    private final class UiExperimentListener implements ExperimentListener {

        @Override
        public void onExperimentStateChanged(ExperimentState newState) {
            SwingUtilities.invokeLater(() -> progressPanel.setStatus(newState.toString()));
        }

        @Override
        public void onChunkStarted(int chunkIndex, int totalChunks, Path chunkFile) {
            SwingUtilities.invokeLater(
                    () -> progressPanel.setCurrentChunk(chunkIndex, totalChunks, chunkFile.getFileName().toString()));
        }

        @Override
        public void onChunkCompleted(ChunkOutcome outcome) {
            SwingUtilities.invokeLater(() -> {
                resultsTableModel.addOutcome(outcome);
                if (runner != null) {
                    progressPanel.setProgress(outcome.chunkIndex(), runner.totalChunkCount());
                    // Keep summary current after every chunk (including Run Next / partial runs).
                    summaryPanel.update(runner.summary());
                }
                progressPanel.appendLog("Chunk " + outcome.chunkIndex() + " (" + outcome.chunkFileName() + "): "
                        + outcome.status() + (outcome.errorMessage() != null ? " - " + outcome.errorMessage() : ""));
            });
        }

        @Override
        public void onLogMessage(String message) {
            SwingUtilities.invokeLater(() -> progressPanel.appendLog(message));
        }
    }
}
