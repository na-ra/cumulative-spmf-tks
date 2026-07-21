package com.cumulativespmftks.environment;

import com.cumulativespmftks.environment.JarInspector.JarInspectionResult;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Sanity-checks the actual jar supplied with this project at {@code libs/spmf.jar}.
 * This is intentionally tolerant: if the jar has not been placed yet, the test is
 * skipped with a clear reason instead of failing the whole build, per the project's
 * error-handling requirements.
 */
class SuppliedJarInspectionTest {

    private static final Path SUPPLIED_JAR_PATH = Path.of("libs", "spmf.jar");

    @Test
    void suppliedJar_containsAlgoTksAndMemoryLogger() throws IOException {
        assumeTrue(Files.isRegularFile(SUPPLIED_JAR_PATH),
                "Skipping: libs/spmf.jar is not present in this checkout.");

        JarInspectionResult result = new JarInspector().inspect(SUPPLIED_JAR_PATH);

        assertTrue(result.allRequiredClassesPresent(),
                "Supplied jar must contain both AlgoTKS and MemoryLogger");
        assertTrue(result.sha256().matches("[0-9a-f]{64}"));
    }
}
