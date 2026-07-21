package com.cumulativespmftks.cumulative;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RunDirectoryTest {

    @Test
    void createNew_createsRunFolderWithOutputsSubfolder(@TempDir Path runsBase) throws Exception {
        RunDirectory runDirectory = RunDirectory.createNew(runsBase, Instant.parse("2026-07-18T16:30:45Z"));

        assertTrue(Files.isDirectory(runDirectory.root()));
        assertTrue(Files.isDirectory(runDirectory.outputsDirectory()));
        assertTrue(runDirectory.root().startsWith(runsBase));
    }

    @Test
    void createNew_exposesExpectedFilePaths(@TempDir Path runsBase) throws Exception {
        RunDirectory runDirectory = RunDirectory.createNew(runsBase, Instant.parse("2026-07-18T16:30:45Z"));

        assertEquals(runDirectory.root().resolve("cumulative.spmf"), runDirectory.cumulativeDatabaseFile());
        assertEquals(runDirectory.root().resolve("metrics.csv"), runDirectory.metricsCsvFile());
        assertEquals(runDirectory.root().resolve("metrics.json"), runDirectory.metricsJsonFile());
        assertEquals(runDirectory.root().resolve("experiment-config.json"), runDirectory.experimentConfigFile());
        assertEquals(runDirectory.root().resolve("experiment.log"), runDirectory.experimentLogFile());
    }

    @Test
    void createNew_calledTwiceWithSameTimestamp_producesDistinctDirectories(@TempDir Path runsBase) throws Exception {
        Instant timestamp = Instant.parse("2026-07-18T16:30:45Z");

        RunDirectory first = RunDirectory.createNew(runsBase, timestamp);
        RunDirectory second = RunDirectory.createNew(runsBase, timestamp);

        assertNotEquals(first.root(), second.root());
        assertTrue(Files.isDirectory(first.root()));
        assertTrue(Files.isDirectory(second.root()));
    }

    @Test
    void outputFileForChunkIndex_isZeroPaddedAndInsideOutputsDirectory(@TempDir Path runsBase) throws Exception {
        RunDirectory runDirectory = RunDirectory.createNew(runsBase, Instant.parse("2026-07-18T16:30:45Z"));

        Path output = runDirectory.outputFileForChunkIndex(3);

        assertEquals(runDirectory.outputsDirectory().resolve("tks_after_chunk_003.txt"), output);
    }
}
