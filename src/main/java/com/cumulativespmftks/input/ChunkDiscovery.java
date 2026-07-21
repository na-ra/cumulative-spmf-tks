package com.cumulativespmftks.input;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Discovers the ordered list of chunk files inside a directory.
 *
 * <p>Ordering rules (see project spec section 7):
 * <ol>
 *   <li>If {@code manifest.json} exists, chunks are processed in the order it declares.</li>
 *   <li>Otherwise, natural numeric filename ordering is used
 *       (so {@code chunk_2.txt} comes before {@code chunk_10.txt}).</li>
 * </ol>
 *
 * <p>Never relies on plain lexicographical ordering, and never modifies the original
 * chunk files.
 */
public final class ChunkDiscovery {

    private final ManifestReader manifestReader;

    public ChunkDiscovery() {
        this(new ManifestReader());
    }

    public ChunkDiscovery(ManifestReader manifestReader) {
        this.manifestReader = manifestReader;
    }

    public record DiscoveryResult(List<Path> orderedChunks, boolean manifestUsed, Path manifestPath) {
    }

    public DiscoveryResult discover(Path chunkDirectory) throws IOException, ManifestParseException, ChunkDiscoveryException {
        if (!Files.isDirectory(chunkDirectory)) {
            throw new ChunkDiscoveryException(
                    "Chunk directory does not exist or is not a directory: " + chunkDirectory.toAbsolutePath());
        }
        if (!Files.isReadable(chunkDirectory)) {
            throw new ChunkDiscoveryException(
                    "Chunk directory is not readable: " + chunkDirectory.toAbsolutePath());
        }

        Optional<Manifest> manifest = manifestReader.readIfPresent(chunkDirectory);
        DiscoveryResult result = manifest.isPresent()
                ? discoverFromManifest(chunkDirectory, manifest.get())
                : discoverNatural(chunkDirectory);

        rejectDuplicateFiles(result.orderedChunks());
        return result;
    }

    private DiscoveryResult discoverFromManifest(Path dir, Manifest manifest) throws ChunkDiscoveryException {
        Set<String> seenNames = new HashSet<>();
        List<Path> ordered = new ArrayList<>();

        for (String name : manifest.chunks()) {
            if (!seenNames.add(name)) {
                throw new ChunkDiscoveryException(MANIFEST_DUPLICATE_PREFIX + name);
            }
            Path chunkPath = dir.resolve(name);
            if (!Files.isRegularFile(chunkPath)) {
                throw new ChunkDiscoveryException(
                        "manifest.json references a chunk file that does not exist: " + name);
            }
            ordered.add(chunkPath);
        }

        return new DiscoveryResult(List.copyOf(ordered), true, dir.resolve(ManifestReader.MANIFEST_FILE_NAME));
    }

    private static final String MANIFEST_DUPLICATE_PREFIX =
            "manifest.json lists the same chunk file more than once: ";

    private DiscoveryResult discoverNatural(Path dir) throws IOException, ChunkDiscoveryException {
        List<Path> files;
        try (var stream = Files.list(dir)) {
            files = stream
                    .filter(Files::isRegularFile)
                    .filter(p -> !p.getFileName().toString().equalsIgnoreCase(ManifestReader.MANIFEST_FILE_NAME))
                    .filter(p -> !p.getFileName().toString().startsWith("."))
                    .sorted(ChunkOrdering.naturalNumericComparator())
                    .toList();
        }

        if (files.isEmpty()) {
            throw new ChunkDiscoveryException("No chunk files were found in directory: " + dir.toAbsolutePath());
        }

        return new DiscoveryResult(files, false, null);
    }

    private void rejectDuplicateFiles(List<Path> orderedChunks) throws ChunkDiscoveryException {
        Map<Object, Path> seenRealPaths = new HashMap<>();
        for (Path chunk : orderedChunks) {
            Object key;
            try {
                key = chunk.toRealPath();
            } catch (IOException e) {
                key = chunk.toAbsolutePath().normalize();
            }
            Path previous = seenRealPaths.putIfAbsent(key, chunk);
            if (previous != null) {
                throw new ChunkDiscoveryException(
                        "Duplicate chunk file detected: \"" + previous.getFileName()
                                + "\" and \"" + chunk.getFileName() + "\" refer to the same file.");
            }
        }
    }
}
