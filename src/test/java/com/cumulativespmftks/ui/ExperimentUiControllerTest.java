package com.cumulativespmftks.ui;

import com.cumulativespmftks.validation.PreflightValidator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.SwingUtilities;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Exercises the UI controller's Validate / Reset button wiring and dialog seams
 * without launching a real modal dialog. Heavy TKS execution is covered by
 * {@link com.cumulativespmftks.experiment.ExperimentRunnerRealTksIntegrationTest};
 * this class only verifies that the Swing mediation layer stays responsive and
 * that button enablement matches the expected Validate -&gt; Run -&gt; Reset lifecycle.
 */
class ExperimentUiControllerTest {

    private static final Path SUPPLIED_JAR = Path.of("libs", "spmf.jar");
    private static final Path SAMPLE_CHUNKS = Path.of("sample-data", "chunks");

    @BeforeAll
    static void enableHeadless() {
        System.setProperty("java.awt.headless", "true");
    }

    @Test
    void validate_withValidSampleDataset_enablesRunButtons(@TempDir Path tempDir) throws Exception {
        assumeTrue(new PreflightValidator().validate(SUPPLIED_JAR).isSuccessful(),
                "Skipping: supplied jar is missing or incompatible with this JVM.");

        Fixture fixture = createFixtureOnEdt();
        fixture.configurationPanel.setJarPath(SUPPLIED_JAR);
        setFieldText(fixture.configurationPanel, SAMPLE_CHUNKS.toString(), tempDir.toString());

        clickOnEdt(fixture.controlsPanel.validateButton());

        assertTrue(waitUntil(() -> fixture.controlsPanel.runNextChunkButton().isEnabled(), 20, TimeUnit.SECONDS),
                "Run Next Chunk should become enabled after successful validation");
        assertTrue(fixture.controlsPanel.runAllButton().isEnabled());
        assertFalse(fixture.controlsPanel.cancelButton().isEnabled());
        assertTrue(fixture.dialogs.errors.isEmpty(), "successful validation must not show an error dialog");

        clickOnEdt(fixture.controlsPanel.resetButton());
        assertFalse(fixture.controlsPanel.runNextChunkButton().isEnabled(),
                "Reset should clear the validated state and disable Run buttons");
        fixture.controller.shutdown();
    }

    @Test
    void validate_withMissingChunkDirectory_showsErrorDialogAndKeepsRunDisabled(@TempDir Path tempDir)
            throws Exception {
        Fixture fixture = createFixtureOnEdt();
        fixture.configurationPanel.setJarPath(SUPPLIED_JAR);
        setFieldText(fixture.configurationPanel, tempDir.resolve("does-not-exist").toString(), tempDir.toString());

        clickOnEdt(fixture.controlsPanel.validateButton());

        assertTrue(waitUntil(() -> !fixture.dialogs.errors.isEmpty(), 20, TimeUnit.SECONDS),
                "Validation failure should surface through DialogPresenter.showError");
        assertFalse(fixture.controlsPanel.runNextChunkButton().isEnabled());
        assertFalse(fixture.controlsPanel.runAllButton().isEnabled());
        fixture.controller.shutdown();
    }

    @Test
    void runNextChunk_withoutPriorValidation_showsWarning(@TempDir Path tempDir) throws Exception {
        Fixture fixture = createFixtureOnEdt();
        setFieldText(fixture.configurationPanel, SAMPLE_CHUNKS.toString(), tempDir.toString());

        // Force-enable the button so we can exercise the controller's guard path directly
        // (in normal UI use the button stays disabled until Validate succeeds).
        SwingUtilities.invokeAndWait(() -> fixture.controlsPanel.setState(true, true, true, false, true));
        clickOnEdt(fixture.controlsPanel.runNextChunkButton());

        assertTrue(waitUntil(() -> !fixture.dialogs.warnings.isEmpty(), 5, TimeUnit.SECONDS));
        assertTrue(fixture.dialogs.warnings.getFirst().contains("Validate"));
        fixture.controller.shutdown();
    }

    private static Fixture createFixtureOnEdt() throws Exception {
        AtomicReference<Fixture> ref = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            RecordingDialogPresenter dialogs = new RecordingDialogPresenter();
            ConfigurationPanel configurationPanel = new ConfigurationPanel();
            ControlsPanel controlsPanel = new ControlsPanel();
            ProgressPanel progressPanel = new ProgressPanel();
            ResultsTablePanel resultsTablePanel = new ResultsTablePanel();
            SummaryPanel summaryPanel = new SummaryPanel();
            ExperimentUiController controller = new ExperimentUiController(dialogs, configurationPanel, controlsPanel,
                    progressPanel, resultsTablePanel.tableModel(), summaryPanel);
            controller.attach();
            ref.set(new Fixture(controller, configurationPanel, controlsPanel, progressPanel, summaryPanel, dialogs));
        });
        return ref.get();
    }

    private static void setFieldText(ConfigurationPanel panel, String chunkDirectory, String outputDirectory)
            throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            // ConfigurationPanel has no setters for these; write through the fields' public text API
            // via package-visible accessors if available, otherwise use reflection-free path fields.
            // The panel exposes Path getters only - set text by temporarily constructing Paths through
            // the already-public setJarPath and by using package-visible test hooks below.
            panel.setChunkDirectoryForTest(Path.of(chunkDirectory));
            panel.setOutputBaseDirectoryForTest(Path.of(outputDirectory));
        });
    }

    private static void clickOnEdt(javax.swing.AbstractButton button) throws Exception {
        SwingUtilities.invokeAndWait(button::doClick);
    }

    private static boolean waitUntil(java.util.concurrent.Callable<Boolean> condition, long timeout, TimeUnit unit)
            throws Exception {
        long deadline = System.nanoTime() + unit.toNanos(timeout);
        while (System.nanoTime() < deadline) {
            AtomicReference<Boolean> value = new AtomicReference<>(false);
            SwingUtilities.invokeAndWait(() -> {
                try {
                    value.set(Boolean.TRUE.equals(condition.call()));
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
            if (value.get()) {
                return true;
            }
            Thread.sleep(50);
        }
        return false;
    }

    private record Fixture(ExperimentUiController controller, ConfigurationPanel configurationPanel,
            ControlsPanel controlsPanel, ProgressPanel progressPanel, SummaryPanel summaryPanel,
            RecordingDialogPresenter dialogs) {
    }

    private static final class RecordingDialogPresenter implements DialogPresenter {
        final List<String> errors = new ArrayList<>();
        final List<String> warnings = new ArrayList<>();

        @Override
        public void showError(String message, String title) {
            errors.add(message);
        }

        @Override
        public void showWarning(String message, String title) {
            warnings.add(message);
        }

        @Override
        public boolean confirmYesNo(String message, String title) {
            return true;
        }
    }
}
