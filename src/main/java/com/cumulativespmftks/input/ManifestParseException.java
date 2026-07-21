package com.cumulativespmftks.input;

/**
 * Raised when a {@code manifest.json} file is present but corrupted, incomplete,
 * or otherwise cannot be trusted to declare a chunk order.
 */
public final class ManifestParseException extends Exception {

    public ManifestParseException(String message) {
        super(message);
    }

    public ManifestParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
