package com.cumulativespmftks.environment;

/**
 * Snapshot of the JVM and operating system the application is currently running on.
 * Used both for preflight compatibility checks and for reproducibility records.
 */
public record RuntimeInfo(
        int javaFeatureVersion,
        String javaVersionString,
        String javaVendor,
        String osName,
        String osVersion,
        String osArch,
        int availableProcessors) {

    public static RuntimeInfo capture() {
        Runtime.Version version = Runtime.version();
        return new RuntimeInfo(
                version.feature(),
                version.toString(),
                System.getProperty("java.vendor", "unknown"),
                System.getProperty("os.name", "unknown"),
                System.getProperty("os.version", "unknown"),
                System.getProperty("os.arch", "unknown"),
                Runtime.getRuntime().availableProcessors());
    }
}
