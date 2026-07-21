package com.cumulativespmftks.environment;

import com.cumulativespmftks.environment.JarInspector.ClassInfo;
import com.cumulativespmftks.environment.JarInspector.JarInspectionResult;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JarInspectorTest {

    private final JarInspector jarInspector = new JarInspector();

    @Test
    void inspect_detectsBothRequiredClassesAndTheirClassFileVersion(@TempDir Path tempDir) throws IOException {
        // Java 25 == class-file major version 69; Java 17 == major version 61.
        Path jar = buildSyntheticJar(tempDir, java.util.Map.of(
                JarInspector.ALGO_TKS_ENTRY, classFileHeader(69, 0),
                JarInspector.MEMORY_LOGGER_ENTRY, classFileHeader(61, 0)));

        JarInspectionResult result = jarInspector.inspect(jar);

        assertTrue(result.allRequiredClassesPresent());
        assertEquals(25, result.maxRequiredJavaFeatureVersion(), "max required feature version should be the highest of the two classes");
        assertEquals(64, result.sha256().length(), "SHA-256 hex digest must be 64 characters");
        assertTrue(result.sha256().matches("[0-9a-f]{64}"));

        ClassInfo algoTks = result.requiredClasses().stream()
                .filter(c -> c.entryName().equals(JarInspector.ALGO_TKS_ENTRY))
                .findFirst().orElseThrow();
        assertEquals(69, algoTks.majorVersion());
        assertEquals(25, algoTks.requiredJavaFeatureVersion());
    }

    @Test
    void inspect_reportsMissingClassesWithoutThrowing(@TempDir Path tempDir) throws IOException {
        Path jar = buildSyntheticJar(tempDir, java.util.Map.of());

        JarInspectionResult result = jarInspector.inspect(jar);

        assertFalse(result.allRequiredClassesPresent());
        assertTrue(result.requiredClasses().stream().noneMatch(ClassInfo::present));
    }

    @Test
    void inspect_missingJarFile_throwsIOException(@TempDir Path tempDir) {
        Path missing = tempDir.resolve("does-not-exist.jar");
        assertThrows(IOException.class, () -> jarInspector.inspect(missing));
    }

    @Test
    void computeSha256_isDeterministic(@TempDir Path tempDir) throws IOException {
        Path jar = buildSyntheticJar(tempDir, java.util.Map.of(
                JarInspector.ALGO_TKS_ENTRY, classFileHeader(69, 0)));

        String first = jarInspector.computeSha256(jar);
        String second = jarInspector.computeSha256(jar);

        assertEquals(first, second);
    }

    private static byte[] classFileHeader(int major, int minor) {
        return new byte[] {
                (byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE,
                (byte) (minor >> 8), (byte) minor,
                (byte) (major >> 8), (byte) major,
                0, 0, 0, 0 // a few trailing padding bytes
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
