package com.cumulativespmftks.environment;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Reads structural information out of the supplied SPMF jar (checksum, class-file
 * versions, presence of the classes this application depends on) without ever
 * modifying the file itself.
 */
public final class JarInspector {

    /** Class-file major version corresponding to Java's feature release 8. */
    private static final int MAJOR_VERSION_OFFSET = 44;

    public static final String ALGO_TKS_ENTRY =
            "ca/pfv/spmf/algorithms/sequentialpatterns/spam/AlgoTKS.class";
    public static final String MEMORY_LOGGER_ENTRY =
            "ca/pfv/spmf/tools/MemoryLogger.class";

    private static final List<String> REQUIRED_ENTRIES = List.of(ALGO_TKS_ENTRY, MEMORY_LOGGER_ENTRY);

    public record ClassInfo(String entryName, boolean present, int majorVersion, int minorVersion) {
        public int requiredJavaFeatureVersion() {
            return majorVersion - MAJOR_VERSION_OFFSET;
        }
    }

    public record JarInspectionResult(
            Path jarPath,
            long sizeBytes,
            String sha256,
            List<ClassInfo> requiredClasses,
            boolean allRequiredClassesPresent,
            int maxRequiredJavaFeatureVersion) {
    }

    public JarInspectionResult inspect(Path jarPath) throws IOException {
        if (!Files.isRegularFile(jarPath)) {
            throw new IOException("JAR file not found: " + jarPath);
        }

        long sizeBytes = Files.size(jarPath);
        String sha256 = computeSha256(jarPath);

        List<ClassInfo> classInfos;
        try (ZipFile zipFile = new ZipFile(jarPath.toFile())) {
            classInfos = REQUIRED_ENTRIES.stream()
                    .map(entryName -> readClassInfo(zipFile, entryName))
                    .toList();
        }

        boolean allPresent = classInfos.stream().allMatch(ClassInfo::present);
        int maxFeatureVersion = classInfos.stream()
                .filter(ClassInfo::present)
                .mapToInt(ClassInfo::requiredJavaFeatureVersion)
                .max()
                .orElse(-1);

        return new JarInspectionResult(jarPath, sizeBytes, sha256, classInfos, allPresent, maxFeatureVersion);
    }

    public String computeSha256(Path jarPath) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available on this JVM", e);
        }

        byte[] buffer = new byte[8192];
        try (InputStream in = Files.newInputStream(jarPath)) {
            int read;
            while ((read = in.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
        }

        byte[] hash = digest.digest();
        StringBuilder hex = new StringBuilder(hash.length * 2);
        for (byte b : hash) {
            hex.append(String.format("%02x", b));
        }
        return hex.toString();
    }

    private ClassInfo readClassInfo(ZipFile zipFile, String entryName) {
        ZipEntry entry = zipFile.getEntry(entryName);
        if (entry == null) {
            return new ClassInfo(entryName, false, -1, -1);
        }

        try (InputStream in = zipFile.getInputStream(entry)) {
            byte[] header = in.readNBytes(8);
            if (header.length < 8 || (header[0] & 0xFF) != 0xCA || (header[1] & 0xFF) != 0xFE
                    || (header[2] & 0xFF) != 0xBA || (header[3] & 0xFF) != 0xBE) {
                return new ClassInfo(entryName, true, -1, -1);
            }
            int minor = ((header[4] & 0xFF) << 8) | (header[5] & 0xFF);
            int major = ((header[6] & 0xFF) << 8) | (header[7] & 0xFF);
            return new ClassInfo(entryName, true, major, minor);
        } catch (IOException e) {
            return new ClassInfo(entryName, true, -1, -1);
        }
    }
}
