package com.cumulativespmftks.validation;

import com.cumulativespmftks.environment.JarInspector;
import com.cumulativespmftks.validation.PreflightValidator.PreflightResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PreflightValidatorTest {

    private final PreflightValidator validator = new PreflightValidator();

    @Test
    void validate_missingJar_reportsClearError(@TempDir Path tempDir) {
        Path missing = tempDir.resolve("missing.jar");

        PreflightResult result = validator.validate(missing);

        assertFalse(result.jarExists());
        assertFalse(result.isSuccessful());
        assertTrue(result.errors().get(0).contains("not found"));
    }

    @Test
    void validate_jarWithBothClassesAtSupportedVersion_isCompatibleOnAnyModernJvm(@TempDir Path tempDir) throws IOException {
        // Java 17 (major 61) is safely below any JVM this test suite runs on (JUnit 5 requires Java 17+).
        Path jar = buildSyntheticJar(tempDir, java.util.Map.of(
                JarInspector.ALGO_TKS_ENTRY, classFileHeader(61, 0),
                JarInspector.MEMORY_LOGGER_ENTRY, classFileHeader(61, 0)));

        PreflightResult result = validator.validate(jar);

        assertTrue(result.jarExists());
        assertTrue(result.jarInspection().allRequiredClassesPresent());
        assertEquals(17, result.requiredJavaFeatureVersion());
        assertTrue(result.javaRuntimeCompatible());
        assertTrue(result.isSuccessful());
    }

    @Test
    void validate_jarRequiringFutureJavaVersion_reportsIncompatibility(@TempDir Path tempDir) throws IOException {
        // Class-file major version 200 corresponds to a Java feature version far beyond
        // anything currently released, guaranteeing the compatibility check fails.
        Path jar = buildSyntheticJar(tempDir, java.util.Map.of(
                JarInspector.ALGO_TKS_ENTRY, classFileHeader(200, 0),
                JarInspector.MEMORY_LOGGER_ENTRY, classFileHeader(200, 0)));

        PreflightResult result = validator.validate(jar);

        assertFalse(result.javaRuntimeCompatible());
        assertFalse(result.isSuccessful());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("Incompatible Java runtime")));
    }

    @Test
    void validate_jarMissingRequiredClasses_reportsError(@TempDir Path tempDir) throws IOException {
        Path jar = buildSyntheticJar(tempDir, java.util.Map.of());

        PreflightResult result = validator.validate(jar);

        assertFalse(result.isSuccessful());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("missing")));
    }

    private static byte[] classFileHeader(int major, int minor) {
        return new byte[] {
                (byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE,
                (byte) (minor >> 8), (byte) minor,
                (byte) (major >> 8), (byte) major
        };
    }

    private static Path buildSyntheticJar(Path dir, java.util.Map<String, byte[]> entries) throws IOException {
        Path jar = dir.resolve("synthetic.jar");
        try (ByteArrayOutputStream buffer = new ByteArrayOutputStream();
             ZipOutputStream zos = new ZipOutputStream(buffer)) {
            for (var entry : entries.entrySet()) {
                zos.putNextEntry(new ZipEntry(entry.getKey()));
                zos.write(entry.getValue());
                zos.closeEntry();
            }
            zos.finish();
            Files.write(jar, buffer.toByteArray());
        }
        return jar;
    }
}
