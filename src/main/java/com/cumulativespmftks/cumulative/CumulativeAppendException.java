package com.cumulativespmftks.cumulative;

import java.io.IOException;

/**
 * Raised when a chunk could not be safely appended to the cumulative database.
 * Callers must treat this as "do not run TKS for this chunk" (see project spec
 * section 8): the cumulative file is left exactly as it was before the failed
 * append attempt.
 */
public final class CumulativeAppendException extends IOException {

    public CumulativeAppendException(String message) {
        super(message);
    }

    public CumulativeAppendException(String message, Throwable cause) {
        super(message, cause);
    }
}
