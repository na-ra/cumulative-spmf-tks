package com.cumulativespmftks.validation;

import com.cumulativespmftks.environment.JarInspector;
import com.cumulativespmftks.environment.JarInspector.JarInspectionResult;
import com.cumulativespmftks.environment.RuntimeInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Verifies, before any TKS execution is attempted, that the supplied SPMF jar exists,
 * contains the required classes, and that the running JVM is new enough to load them.
 *
 * This validator intentionally only covers the environment/JAR concerns of Phase 1.
 * Chunk-directory and parameter validation are added in Phase 2.
 */
public final class PreflightValidator {

    private final JarInspector jarInspector;

    public PreflightValidator() {
        this(new JarInspector());
    }

    public PreflightValidator(JarInspector jarInspector) {
        this.jarInspector = jarInspector;
    }

    public record PreflightResult(
            Path jarPath,
            boolean jarExists,
            JarInspectionResult jarInspection,
            RuntimeInfo runtimeInfo,
            int requiredJavaFeatureVersion,
            boolean javaRuntimeCompatible,
            List<String> errors) {

        public boolean isSuccessful() {
            return errors.isEmpty();
        }
    }

    public PreflightResult validate(Path jarPath) {
        List<String> errors = new ArrayList<>();
        RuntimeInfo runtimeInfo = RuntimeInfo.capture();

        boolean jarExists = Files.isRegularFile(jarPath);
        if (!jarExists) {
            errors.add("Supplied SPMF jar was not found at: " + jarPath.toAbsolutePath());
            return new PreflightResult(jarPath, false, null, runtimeInfo, -1, false, errors);
        }

        JarInspectionResult inspection;
        try {
            inspection = jarInspector.inspect(jarPath);
        } catch (IOException e) {
            errors.add("Failed to inspect SPMF jar at " + jarPath.toAbsolutePath() + ": " + e.getMessage());
            return new PreflightResult(jarPath, true, null, runtimeInfo, -1, false, errors);
        }

        if (!inspection.allRequiredClassesPresent()) {
            errors.add("Supplied jar is missing one or more required classes: "
                    + JarInspector.ALGO_TKS_ENTRY + ", " + JarInspector.MEMORY_LOGGER_ENTRY);
        }

        int requiredFeatureVersion = inspection.maxRequiredJavaFeatureVersion();
        boolean javaCompatible = requiredFeatureVersion > 0
                && runtimeInfo.javaFeatureVersion() >= requiredFeatureVersion;

        if (requiredFeatureVersion > 0 && !javaCompatible) {
            errors.add(String.format(
                    "Incompatible Java runtime: the supplied jar requires Java %d or newer to load "
                            + "AlgoTKS/MemoryLogger, but this JVM reports Java %d (%s). "
                            + "Install/select a JDK %d+ runtime before running experiments.",
                    requiredFeatureVersion, runtimeInfo.javaFeatureVersion(), runtimeInfo.javaVersionString(),
                    requiredFeatureVersion));
        }

        return new PreflightResult(jarPath, true, inspection, runtimeInfo, requiredFeatureVersion,
                javaCompatible, errors);
    }
}
