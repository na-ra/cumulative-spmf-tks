package com.cumulativespmftks.worker;

import com.google.gson.Gson;

import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Everything needed to launch a worker JVM: the {@code java} executable, the JVM
 * arguments (memory settings etc.), and the classpath.
 *
 * <p>The project spec (section 9) requires that the exact same JVM memory arguments
 * be used for every chunk in an experiment - build one {@code WorkerLaunchConfig} per
 * experiment and reuse it for every {@link WorkerProcessRunner#run} call.
 */
public record WorkerLaunchConfig(Path javaExecutable, List<String> jvmArguments, String classpath) {

    public WorkerLaunchConfig(Path javaExecutable, List<String> jvmArguments, String classpath) {
        this.javaExecutable = javaExecutable;
        this.jvmArguments = List.copyOf(jvmArguments);
        this.classpath = classpath;
    }

    /**
     * Builds a config that launches the worker with the currently running JVM
     * (same {@code java.home}) and a classpath assembled from the current process's
     * own classes, the Gson library, and the supplied SPMF jar - so callers never
     * need to know how this application itself is packaged (classes directory during
     * development, or a jar once distributed).
     */
    public static WorkerLaunchConfig defaultForCurrentJvm(Path suppliedJarPath, List<String> jvmArguments) {
        String javaHome = System.getProperty("java.home");
        boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        Path javaExecutable = Path.of(javaHome, "bin", windows ? "java.exe" : "java");

        List<String> classpathEntries = new ArrayList<>();
        classpathEntries.add(codeSourceLocation(TksWorkerMain.class));
        classpathEntries.add(codeSourceLocation(Gson.class));
        classpathEntries.add(suppliedJarPath.toAbsolutePath().toString());

        String classpath = String.join(System.getProperty("path.separator"), classpathEntries);
        return new WorkerLaunchConfig(javaExecutable, jvmArguments, classpath);
    }

    private static String codeSourceLocation(Class<?> clazz) {
        try {
            return Path.of(clazz.getProtectionDomain().getCodeSource().getLocation().toURI())
                    .toAbsolutePath().toString();
        } catch (URISyntaxException | NullPointerException e) {
            throw new IllegalStateException("Could not determine classpath location for " + clazz, e);
        }
    }
}
