package com.cumulativespmftks.input;

import java.util.List;

/**
 * Shape of the optional {@code manifest.json} file that declares an explicit chunk
 * processing order. Example:
 * <pre>{@code
 * {
 *   "chunks": ["chunk_002.txt", "chunk_001.txt", "chunk_003.txt"]
 * }
 * }</pre>
 */
public record Manifest(List<String> chunks) {
}
