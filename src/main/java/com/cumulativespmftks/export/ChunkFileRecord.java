package com.cumulativespmftks.export;

/**
 * One entry in the ordered chunk list recorded for reproducibility (path, size,
 * optional SHA-256 of the original chunk file - never modified by the application).
 */
public record ChunkFileRecord(String path, long sizeBytes, String sha256) {
}
