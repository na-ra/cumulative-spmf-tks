package com.cumulativespmftks.input;

/**
 * Raised when the set of chunk files in a directory cannot be resolved into a
 * valid, unambiguous, ordered list (missing directory, no chunks, missing or
 * duplicated files referenced by a manifest, etc.).
 */
public final class ChunkDiscoveryException extends Exception {

    public ChunkDiscoveryException(String message) {
        super(message);
    }

    public ChunkDiscoveryException(String message, Throwable cause) {
        super(message, cause);
    }
}
