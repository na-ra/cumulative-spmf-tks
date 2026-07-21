package com.cumulativespmftks;

import com.cumulativespmftks.environment.LoggingBootstrap;
import com.cumulativespmftks.environment.RuntimeInfo;
import com.cumulativespmftks.ui.MainWindow;

import javax.swing.SwingUtilities;
import java.nio.file.Path;
import java.util.logging.Logger;

/**
 * Application entry point. Boots logging, then launches the Swing UI on the Event
 * Dispatch Thread. All environment/JAR/input validation happens interactively from
 * the UI's "Validate" button (see {@link com.cumulativespmftks.validation.PreflightValidator}
 * and {@link com.cumulativespmftks.validation.InputValidator}), since the JAR path
 * and dataset are user-configurable rather than fixed at startup.
 */
public final class Application {

    private static final Logger LOG = Logger.getLogger(Application.class.getName());
    private static final Path DEFAULT_JAR_PATH = Path.of("libs", "spmf.jar");

    private Application() {
    }

    public static void main(String[] args) {
        LoggingBootstrap.initialize();

        Path jarPath = args.length > 0 ? Path.of(args[0]) : DEFAULT_JAR_PATH;

        LOG.info("Cumulative SPMF-TKS starting up.");
        RuntimeInfo runtimeInfo = RuntimeInfo.capture();
        LOG.info(() -> "Detected JVM: Java " + runtimeInfo.javaFeatureVersion()
                + " (" + runtimeInfo.javaVersionString() + ", " + runtimeInfo.javaVendor() + ") on "
                + runtimeInfo.osName() + " " + runtimeInfo.osVersion() + " (" + runtimeInfo.osArch() + "), "
                + runtimeInfo.availableProcessors() + " available processors.");

        SwingUtilities.invokeLater(() -> new MainWindow(jarPath).setVisible(true));
    }
}
