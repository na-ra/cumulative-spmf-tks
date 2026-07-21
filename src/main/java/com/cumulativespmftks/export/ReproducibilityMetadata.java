package com.cumulativespmftks.export;

import com.cumulativespmftks.environment.JarInspector;
import com.cumulativespmftks.environment.RuntimeInfo;
import com.cumulativespmftks.experiment.ExperimentConfig;
import com.cumulativespmftks.experiment.TksParameters;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable snapshot of everything section 16 of the project spec requires for a
 * reproducible experiment record: app/git identity, SPMF jar checksum, runtime,
 * JVM args, TKS parameters, and the ordered chunk list with sizes (and checksums).
 */
public record ReproducibilityMetadata(
        String applicationName,
        String applicationVersion,
        String gitCommitHash,
        String spmfJarPath,
        String spmfJarSha256,
        long spmfJarSizeBytes,
        RuntimeInfo runtime,
        List<String> jvmArguments,
        int k,
        TksParameters tksParameters,
        List<ChunkFileRecord> orderedChunks,
        String runDirectory) {

    public static ReproducibilityMetadata capture(ExperimentConfig config, Path runDirectoryPath,
            JarInspector jarInspector) throws IOException {
        Path jarPath = config.jarPath().toAbsolutePath().normalize();
        String jarSha = null;
        long jarSize = -1;
        if (Files.isRegularFile(jarPath)) {
            jarSha = jarInspector.computeSha256(jarPath);
            jarSize = Files.size(jarPath);
        }

        List<ChunkFileRecord> chunks = new ArrayList<>();
        for (Path chunk : config.orderedChunks()) {
            Path absolute = chunk.toAbsolutePath().normalize();
            long size = Files.isRegularFile(absolute) ? Files.size(absolute) : -1;
            String sha = Files.isRegularFile(absolute) ? jarInspector.computeSha256(absolute) : null;
            chunks.add(new ChunkFileRecord(absolute.toString(), size, sha));
        }

        return new ReproducibilityMetadata(
                AppInfo.APPLICATION_NAME,
                AppInfo.APPLICATION_VERSION,
                AppInfo.gitCommitHash(),
                jarPath.toString(),
                jarSha,
                jarSize,
                RuntimeInfo.capture(),
                config.jvmArguments(),
                config.k(),
                config.tksParameters(),
                List.copyOf(chunks),
                runDirectoryPath.toAbsolutePath().normalize().toString());
    }

    /** Shape written to {@code experiment-config.json}. */
    public Map<String, Object> toConfigDocument() {
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("applicationName", applicationName);
        document.put("applicationVersion", applicationVersion);
        document.put("gitCommitHash", gitCommitHash);
        document.put("spmfJarPath", spmfJarPath);
        document.put("spmfJarSha256", spmfJarSha256);
        document.put("spmfJarSizeBytes", spmfJarSizeBytes);
        document.put("runtime", runtime);
        document.put("jvmArguments", jvmArguments);
        document.put("k", k);
        document.put("tksParameters", tksParameters);
        document.put("orderedChunks", orderedChunks);
        document.put("runDirectory", runDirectory);
        return document;
    }
}
