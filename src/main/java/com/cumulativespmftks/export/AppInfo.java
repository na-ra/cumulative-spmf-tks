package com.cumulativespmftks.export;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/**
 * Application identity used in reproducibility records (project spec section 16).
 * The git commit hash is best-effort: if git is unavailable or this is not a git
 * checkout, {@link #gitCommitHash()} returns {@code null}.
 */
public final class AppInfo {

    public static final String APPLICATION_NAME = "Cumulative-SPMF-TKS";
    public static final String APPLICATION_VERSION = "0.1.0";

    private AppInfo() {
    }

    /**
     * Resolves the current git commit hash when possible. Prefers {@code git rev-parse HEAD};
     * falls back to reading {@code .git/HEAD} (including simple packed refs). Returns
     * {@code null} when neither approach works.
     */
    public static String gitCommitHash() {
        String fromGit = gitRevParseHead();
        if (fromGit != null) {
            return fromGit;
        }
        return readGitHeadFile(Path.of(".git"));
    }

    private static String gitRevParseHead() {
        try {
            Process process = new ProcessBuilder("git", "rev-parse", "HEAD")
                    .redirectErrorStream(true)
                    .start();
            boolean finished = process.waitFor(3, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                return null;
            }
            if (process.exitValue() != 0) {
                return null;
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line = reader.readLine();
                return line != null && !line.isBlank() ? line.trim() : null;
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String readGitHeadFile(Path gitDir) {
        try {
            Path head = gitDir.resolve("HEAD");
            if (!Files.isRegularFile(head)) {
                return null;
            }
            String content = Files.readString(head, StandardCharsets.UTF_8).trim();
            if (content.startsWith("ref:")) {
                String ref = content.substring("ref:".length()).trim();
                Path refFile = gitDir.resolve(ref);
                if (Files.isRegularFile(refFile)) {
                    return Files.readString(refFile, StandardCharsets.UTF_8).trim();
                }
                return null;
            }
            return content.isBlank() ? null : content;
        } catch (Exception ignored) {
            return null;
        }
    }
}
