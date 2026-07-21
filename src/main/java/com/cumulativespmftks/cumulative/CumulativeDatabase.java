package com.cumulativespmftks.cumulative;

import com.cumulativespmftks.input.SpmfSequenceValidator;

import java.io.BufferedOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.channels.FileChannel;

/**
 * Manages a single experiment's cumulative SPMF database on disk.
 *
 * <p>The full sequence database is never held in Java memory as strings/objects
 * (see project spec section 3): every chunk is read once, appended directly to the
 * cumulative file, and only lightweight counters (sequence count, byte size) are
 * retained in memory. The original chunk files are only ever read, never modified.
 */
public final class CumulativeDatabase {

    private final Path cumulativeFilePath;
    private final SpmfSequenceValidator sequenceValidator;

    private boolean initialized = false;
    private long cumulativeSequenceCount = 0;
    private long cumulativeSizeBytes = 0;

    public CumulativeDatabase(Path cumulativeFilePath) {
        this(cumulativeFilePath, new SpmfSequenceValidator());
    }

    public CumulativeDatabase(Path cumulativeFilePath, SpmfSequenceValidator sequenceValidator) {
        this.cumulativeFilePath = cumulativeFilePath;
        this.sequenceValidator = sequenceValidator;
    }

    public record AppendResult(
            Path chunkFile,
            int newSequenceCount,
            long cumulativeSequenceCount,
            long chunkSizeBytes,
            long cumulativeSizeBytes,
            long appendTimeMillis) {
    }

    /**
     * Creates a brand-new, empty cumulative file for this experiment. Refuses to
     * reuse a file that already exists, so a coding mistake can never cause one
     * experiment's chunks to be appended onto another experiment's data.
     */
    public void initialize() throws IOException {
        Path parent = cumulativeFilePath.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        try (var out = Files.newOutputStream(cumulativeFilePath, StandardOpenOption.CREATE_NEW)) {
            // Intentionally empty: this call's only purpose is to atomically create a fresh, empty file.
        } catch (FileAlreadyExistsException e) {
            throw new CumulativeAppendException(
                    "Refusing to reuse an existing cumulative database file (this would risk mixing "
                            + "experiments): " + cumulativeFilePath.toAbsolutePath(), e);
        }

        cumulativeSequenceCount = 0;
        cumulativeSizeBytes = 0;
        initialized = true;
    }

    /**
     * Appends one chunk file to the cumulative database and returns metrics about
     * the operation. On any failure, the cumulative file is left exactly as it was
     * before this call (no TKS execution should follow a failed append).
     */
    public AppendResult appendChunk(Path chunkFile) throws IOException {
        ensureInitialized();

        long startNanos = System.nanoTime();

        SpmfSequenceValidator.ChunkValidationResult validation = sequenceValidator.validate(chunkFile);
        if (!validation.isValid()) {
            throw new CumulativeAppendException(
                    "Refusing to append chunk " + chunkFile.getFileName()
                            + " because it contains invalid SPMF lines: " + validation.issues());
        }

        byte[] chunkBytes;
        try {
            chunkBytes = Files.readAllBytes(chunkFile);
        } catch (IOException e) {
            throw new CumulativeAppendException(
                    "Failed to read chunk file before appending: " + chunkFile.toAbsolutePath(), e);
        }

        long sizeBeforeAppend = cumulativeSizeBytes;
        // The cumulative file already ends with a newline after every successful append (see below),
        // so a leading newline is only ever needed to defensively repair an unexpected state.
        boolean needsLeadingNewline = sizeBeforeAppend > 0 && !fileEndsWithNewline();
        boolean chunkEndsWithNewline = chunkBytes.length > 0 && chunkBytes[chunkBytes.length - 1] == '\n';

        try (FileOutputStream fos = new FileOutputStream(cumulativeFilePath.toFile(), true);
                BufferedOutputStream out = new BufferedOutputStream(fos)) {
            if (needsLeadingNewline) {
                out.write('\n');
            }
            out.write(chunkBytes);
            if (!chunkEndsWithNewline) {
                out.write('\n');
            }
            out.flush();
            fos.getFD().sync();
        } catch (IOException e) {
            truncateToSizeQuietly(sizeBeforeAppend);
            throw new CumulativeAppendException(
                    "Failed to append chunk " + chunkFile.getFileName() + " to cumulative database "
                            + cumulativeFilePath.toAbsolutePath() + ": " + e.getMessage(), e);
        }

        long appendTimeMillis = Math.max(0, (System.nanoTime() - startNanos) / 1_000_000);
        long newCumulativeSize;
        try {
            newCumulativeSize = Files.size(cumulativeFilePath);
        } catch (IOException e) {
            throw new CumulativeAppendException(
                    "Chunk was appended but the cumulative file size could not be re-read: " + e.getMessage(), e);
        }

        cumulativeSequenceCount += validation.sequenceCount();
        cumulativeSizeBytes = newCumulativeSize;

        return new AppendResult(chunkFile, validation.sequenceCount(), cumulativeSequenceCount,
                chunkBytes.length, cumulativeSizeBytes, appendTimeMillis);
    }

    public long cumulativeSequenceCount() {
        return cumulativeSequenceCount;
    }

    public long cumulativeSizeBytes() {
        return cumulativeSizeBytes;
    }

    public Path cumulativeFilePath() {
        return cumulativeFilePath;
    }

    private void ensureInitialized() {
        if (!initialized) {
            throw new IllegalStateException("CumulativeDatabase.initialize() must be called before appending chunks.");
        }
    }

    private boolean fileEndsWithNewline() throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(cumulativeFilePath.toFile(), "r")) {
            long length = raf.length();
            if (length == 0) {
                return true;
            }
            raf.seek(length - 1);
            return raf.read() == '\n';
        }
    }

    private void truncateToSizeQuietly(long size) {
        try (FileChannel channel = FileChannel.open(cumulativeFilePath, StandardOpenOption.WRITE)) {
            channel.truncate(size);
        } catch (IOException ignored) {
            // Best effort recovery; the original failure is already propagated to the caller.
        }
    }
}
