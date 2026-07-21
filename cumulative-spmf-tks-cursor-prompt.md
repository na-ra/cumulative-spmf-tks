# Cumulative SPMF-TKS — Phased Implementation Prompt

## 1. Role

Act as a senior Java software engineer with experience in experimental data-mining systems, reproducible benchmarking, Java Swing, process isolation, and the SPMF library.

You are working inside a repository named:

`Cumulative-SPMF-TKS`

Implement the project incrementally and carefully. Do not implement all phases at once.

At the end of each phase:

1. Build the project.
2. Run all relevant tests.
3. Summarize the files that were created or modified.
4. Report the test results and any remaining limitations.
5. Stop and wait for my explicit `CONTINUE` instruction.

Do not start the next phase automatically.

---

## 2. Project Context

This project is a reference implementation for repeatedly executing the SPMF TKS algorithm on a sequential database that grows cumulatively through incoming data chunks.

The experiments use static datasets that have already been divided into separate chunk files. These chunks simulate the arrival of new complete sequences over time.

The application must process the chunks in order.

For chunk `C_t`, the cumulative database must be:

`D_t = D_(t-1) ∪ C_t`

TKS must then run from scratch on the entire cumulative database `D_t`.

The expected process is:

1. Read the next chunk.
2. Append the chunk to a cumulative SPMF-format file stored on disk.
3. Run the original SPMF TKS implementation on the complete cumulative file.
4. Save the Top-K output for that stage.
5. Collect execution-time and memory metrics.
6. Display the result in the UI.
7. Continue with the next chunk.

---

## 3. Important Algorithm Boundary

Do not modify the TKS algorithm.

Do not extract, copy, rewrite, or adapt the TKS source code.

Do not attempt to incrementally update TKS's internal vertical bitmap database, PMAP, candidates, support values, or Top-K queue.

Do not reuse the internal state of a previous TKS execution.

Each execution must use a new `AlgoTKS` instance, preferably in a fresh worker JVM.

The supplied `spmf.jar` file is the authoritative TKS implementation.

The JAR contains the following class:

`ca.pfv.spmf.algorithms.sequentialpatterns.spam.AlgoTKS`

The primary API is:

`runAlgorithm(String inputPath, String outputPath, int k)`

The following SPMF memory utility is also available:

`ca.pfv.spmf.tools.MemoryLogger`

Do not keep the complete cumulative dataset as Java strings or objects in application memory. Maintain it as a cumulative file on disk.

---

## 4. Supplied SPMF JAR

I will provide the project with a file named `spmf.jar`.

Place or expect it at:

`libs/spmf.jar`

Do not modify this binary file.

Before implementation:

1. Confirm that the file exists.
2. Inspect its manifest and relevant classes without changing it.
3. Confirm that `AlgoTKS` and `MemoryLogger` are present.
4. Calculate and record its SHA-256 checksum.
5. Detect its required Java class version.
6. Produce a clear error if the installed Java runtime is incompatible.

The supplied JAR has been compiled with Java class-file version 69, corresponding to Java 25. Use JDK 25 unless inspection proves that a different supplied JAR is being used.

Do not silently replace the supplied JAR with another SPMF version.

Preserve the SPMF GPL v3 license information and add an appropriate third-party notice. Do not remove any copyright or licensing information.

---

## 5. Technology Requirements

Use:

- Java 25
- Java Swing for the desktop UI
- Gradle with the Gradle Wrapper
- JUnit 5 for tests
- UTF-8 for all text files
- `java.nio.file` APIs for file operations

Choose a Gradle version that officially supports running with Java 25.

Use a clear layered architecture. Keep UI code, experiment orchestration, file handling, TKS execution, metrics, and export logic separate.

Do not introduce a web server, database server, Spring framework, or unnecessary external framework.

Use a small JSON library only if needed for manifest and result serialization.

---

## 6. Suggested Project Structure

Use a structure similar to:

```text
Cumulative-SPMF-TKS/
├── libs/
│   └── spmf.jar
├── src/
│   ├── main/
│   │   ├── java/
│   │   │   └── com/cumulativespmftks/
│   │   │       ├── Application.java
│   │   │       ├── ui/
│   │   │       ├── experiment/
│   │   │       ├── input/
│   │   │       ├── cumulative/
│   │   │       ├── tks/
│   │   │       ├── worker/
│   │   │       ├── metrics/
│   │   │       ├── export/
│   │   │       └── validation/
│   │   └── resources/
│   └── test/
│       └── java/
├── sample-data/
│   └── chunks/
├── runs/
├── build.gradle
├── settings.gradle
├── gradlew
├── gradlew.bat
├── .gitignore
├── LICENSE
├── THIRD_PARTY_NOTICES.md
└── README.md
```

The exact class names may be improved if a clearer design is available, but preserve separation of responsibilities.

---

## 7. Input Model

The primary input must be a directory containing pre-generated SPMF sequence-database chunks.

Example:

```text
chunks/
├── chunk_001.txt
├── chunk_002.txt
├── chunk_003.txt
└── chunk_004.txt
```

Each non-comment, non-empty line represents one complete sequence and should normally end with `-2`.

Do not split a sequence across multiple chunks.

Support two ordering methods:

1. If `manifest.json` exists, process chunks in the order declared by the manifest.
2. Otherwise, use natural numeric filename ordering so that `chunk_2.txt` appears before `chunk_10.txt`.

Do not rely only on lexicographical ordering.

Validate before starting:

- The directory exists and is readable.
- At least one chunk is present.
- All referenced files exist.
- Files are not duplicated.
- SPMF sequence lines end correctly with `-2`.
- The output directory is writable.
- `k` is a positive integer.
- The supplied JAR exists.
- A compatible Java runtime is available.

SPMF metadata or comment lines beginning with `#`, `%`, or `@` must not be counted as sequences.

Do not modify the original chunk files.

---

## 8. Cumulative Database Behavior

For every new experiment, create a new run directory such as:

`runs/2026-07-18_16-30-45/`

Inside it, create:

- `cumulative.spmf`
- `outputs/`
- `metrics.csv`
- `metrics.json`
- `experiment-config.json`
- `experiment.log`

Start `cumulative.spmf` as a new empty file for every experiment.

When processing a chunk:

1. Append it to `cumulative.spmf`.
2. Preserve the original sequence lines.
3. Ensure a correct newline boundary between two chunks.
4. Flush and close the file before starting TKS.
5. Count the number of newly added sequences.
6. Track the cumulative sequence count.
7. Track the cumulative file size in bytes.

Never accidentally append a new experiment to the cumulative file of an older experiment.

If appending fails, do not run TKS and mark the chunk as failed.

---

## 9. TKS Execution Isolation

Run every TKS execution in a fresh worker JVM.

This is required to:

- Avoid reusing internal TKS state.
- Reduce interference from previous TKS runs.
- Obtain a clearer per-run memory measurement.
- Ensure that each cumulative stage represents a fresh batch execution.

Create a worker entry point such as:

`com.cumulativespmftks.worker.TksWorkerMain`

The worker must:

1. Receive the cumulative input path.
2. Receive the output path.
3. Receive `k`.
4. Optionally receive supported TKS parameters.
5. Create a new `AlgoTKS` object.
6. Measure only the `runAlgorithm(...)` call using `System.nanoTime()`.
7. Execute TKS.
8. Obtain maximum memory from SPMF's `MemoryLogger`.
9. Count the number of patterns returned or written.
10. Print one machine-readable metrics record for the parent process.
11. Exit with code 0 on success and a non-zero code on failure.

Use a robust machine-readable protocol, preferably a JSON line with a unique prefix such as:

`CSTKS_METRICS={...}`

Do not parse arbitrary console text when a structured worker result can be produced.

Capture worker stdout and stderr without blocking or causing a process-buffer deadlock.

The parent application must retain the worker error output in `experiment.log`.

The worker process must use the exact same JVM memory arguments for all chunks in an experiment. Record those arguments in the experiment configuration.

---

## 10. TKS Parameters

The minimum required parameter is:

- `k`

Provide optional advanced inputs for:

- Minimum pattern length
- Maximum pattern length
- Maximum gap
- Show sequence identifiers in output

Only expose options confirmed to exist in the supplied SPMF JAR.

Use the corresponding public `AlgoTKS` setters if available.

Optional fields must have safe defaults matching the original SPMF behavior.

Do not invent TKS parameters.

Record every parameter in `experiment-config.json`.

---

## 11. Required Metrics

For every chunk, collect:

- Chunk index
- Chunk filename
- Number of sequences in the chunk
- Cumulative sequence count
- Chunk size in bytes
- Cumulative database size in bytes
- Append time in milliseconds
- TKS execution time in milliseconds
- Worker wall-clock time in milliseconds
- End-to-end chunk time in milliseconds
- SPMF-reported peak heap memory in MB
- Number of output patterns
- Output file path
- Status
- Error message, if applicable

Define the measurements precisely:

### Append time

Time required to append the current chunk to the cumulative database.

### TKS execution time

Time measured inside the worker immediately around:

`AlgoTKS.runAlgorithm(...)`

Do not include chunk discovery, UI rendering, or result export.

### Worker wall-clock time

Time measured by the parent from worker-process start until worker-process completion. This includes JVM startup and TKS execution.

### End-to-end chunk time

Time from the start of appending the chunk until the result and metrics have been received from the worker.

### Total TKS time

Sum of all successful per-chunk TKS execution times.

### Total experiment time

Wall-clock time from starting the first chunk until completion or failure of the final chunk.

### Memory

Display peak memory for each TKS execution and the maximum peak memory observed across the whole experiment.

Do not sum memory values across chunks. Summing peak-memory values is not a meaningful total-memory metric.

Clearly label this value as:

`SPMF peak heap memory estimate (MB)`

Do not label it as complete operating-system process memory unless OS-level RSS is actually measured.

---

## 12. Output Files

Save a separate TKS result for every cumulative stage:

```text
outputs/
├── tks_after_chunk_001.txt
├── tks_after_chunk_002.txt
├── tks_after_chunk_003.txt
└── tks_after_chunk_004.txt
```

Never overwrite the result of a previous chunk.

Also save:

### `metrics.csv`

One row per chunk with stable column names and UTF-8 encoding.

### `metrics.json`

Include:

- Experiment metadata
- Configuration
- SPMF JAR checksum
- Java version
- Operating system
- Start and end timestamps
- Per-chunk metrics
- Totals
- Failure information

Write CSV and JSON incrementally after every completed chunk so partial results survive a later failure.

---

## 13. User Interface Requirements

Create a simple, clear Swing UI.

The UI must contain:

### Configuration section

- SPMF JAR path
- Chunk-directory selector
- Output-directory selector
- `k` input
- Optional advanced TKS settings
- JVM maximum-heap setting, if implemented

### Controls

- Validate
- Run Next Chunk
- Run All
- Cancel
- Reset

### Progress

- Current chunk
- Completed chunks / total chunks
- Progress bar
- Current status
- Scrollable log area

### Per-chunk results table

Include columns for:

- Index
- Chunk
- New sequences
- Cumulative sequences
- TKS time
- End-to-end time
- Peak memory
- Pattern count
- Status

### Summary section

Display:

- Total chunks processed
- Total cumulative sequences
- Total TKS execution time
- Total experiment wall time
- Maximum observed peak memory
- Final output directory
- Final status

Provide a button for opening the run directory if supported safely on the operating system.

Keep the UI responsive. Never run file appending, TKS, process waiting, or export operations on the Swing Event Dispatch Thread.

Use `SwingWorker`, an executor service, or another safe background-execution mechanism.

Update Swing components only on the Event Dispatch Thread.

---

## 14. Execution Controls

### Run Next Chunk

Process exactly one pending chunk and then stop.

This mode is useful for inspecting the cumulative behavior step by step.

### Run All

Process all remaining chunks sequentially.

Do not run multiple TKS instances in parallel because each run depends on the cumulative database produced by the previous step.

### Cancel

Cancellation must:

1. Stop scheduling new chunks.
2. Terminate the active worker process safely.
3. Preserve completed outputs and metrics.
4. Mark the experiment as cancelled.
5. Keep the UI responsive.

### Reset

Reset the UI and experiment state without deleting previous run directories.

Require confirmation before deleting any generated result.

---

## 15. Error Handling

Provide clear user-facing errors for:

- Missing `spmf.jar`
- Incompatible Java version
- Invalid chunk directory
- Empty chunk directory
- Invalid SPMF sequence
- Invalid `k`
- Unwritable output directory
- Worker-process failure
- TKS exception
- Out-of-memory error
- Missing worker metrics
- Cancelled execution
- Corrupted or incomplete manifest

Do not hide exceptions.

Write technical details and stack traces to the experiment log, but show concise messages in the UI.

If a TKS execution fails for one chunk, stop the experiment by default. Do not continue silently.

---

## 16. Reproducibility Requirements

Record the following for every experiment:

- Application version
- Git commit hash, if available
- SPMF JAR SHA-256
- Java vendor and version
- Operating system
- Available processors
- JVM arguments
- TKS parameters
- Ordered chunk list
- Chunk file sizes
- Optional chunk checksums
- Experiment start and end time

Use the same chunk order and JVM settings for every comparable experiment.

The application must not shuffle chunk order.

---

## 17. Tests

Create automated tests for at least:

- Natural numeric chunk ordering
- Manifest ordering
- SPMF line validation
- Comment and metadata handling
- Sequence counting
- Safe newline insertion
- Cumulative append behavior
- Experiment-state transitions
- Metrics calculations
- CSV export
- JSON export
- Worker-result parsing
- Worker failure handling
- Cancellation behavior where practical

Create a tiny valid SPMF test dataset.

Example sequences may include:

```text
1 -1 2 -1 3 -1 -2
1 2 -1 3 -1 -2
2 -1 4 -1 -2
```

Do not use a large real dataset in unit tests.

Add at least one integration test that executes TKS with the supplied JAR when a compatible Java runtime is available.

If the runtime is incompatible or the JAR is absent, report the integration test as skipped with a clear reason rather than silently passing it.

---

## 18. Implementation Phases

### Phase 0 — Repository and JAR inspection

Do not write application code yet.

- Inspect the repository.
- Inspect the supplied JAR.
- Confirm the Java requirement.
- Confirm the TKS and MemoryLogger APIs.
- Identify licensing information.
- Present the final implementation plan.
- Report any blocker.
- Stop and wait for `CONTINUE`.

### Phase 1 — Project foundation

- Create the Gradle Java 25 project.
- Add the Gradle Wrapper.
- Configure the local JAR dependency.
- Create the package structure.
- Add JUnit 5.
- Add basic logging.
- Add `.gitignore`.
- Add a minimal application entry point.
- Add a preflight environment and JAR validator.
- Build and test.
- Stop and wait for `CONTINUE`.

### Phase 2 — Input discovery and validation

- Implement chunk discovery.
- Implement natural numeric ordering.
- Implement optional manifest ordering.
- Implement SPMF validation.
- Implement sequence counting.
- Create unit tests.
- Build and test.
- Stop and wait for `CONTINUE`.

### Phase 3 — Cumulative database management

- Implement run-directory creation.
- Implement safe cumulative-file initialization.
- Implement chunk appending.
- Handle newline boundaries.
- Measure append time.
- Track cumulative sequence count and file size.
- Add tests.
- Build and test.
- Stop and wait for `CONTINUE`.

### Phase 4 — Isolated TKS worker

- Implement `TksWorkerMain`.
- Integrate `AlgoTKS`.
- Integrate SPMF `MemoryLogger`.
- Implement structured worker metrics.
- Implement parent-side process execution.
- Capture stdout and stderr safely.
- Add a small end-to-end TKS integration test.
- Build and test.
- Stop and wait for `CONTINUE`.

### Phase 5 — Experiment orchestration and metrics

- Implement Run Next Chunk.
- Implement Run All.
- Implement cancellation.
- Implement per-chunk and total metrics.
- Save one TKS output per chunk.
- Implement experiment-state management.
- Add tests.
- Build and test.
- Stop and wait for `CONTINUE`.

### Phase 6 — Swing UI

- Implement configuration controls.
- Implement validation.
- Implement the progress table.
- Implement summary metrics.
- Implement logs and progress.
- Keep the UI responsive.
- Connect Run Next, Run All, Cancel, and Reset.
- Build and manually verify.
- Stop and wait for `CONTINUE`.

### Phase 7 — Result export and reproducibility

- Implement incremental CSV export.
- Implement incremental JSON export.
- Save experiment configuration.
- Save environment and JAR metadata.
- Improve logging and recovery from partial failure.
- Add tests.
- Build and test.
- Stop and wait for `CONTINUE`.

### Phase 8 — Final QA and documentation

- Run the complete test suite.
- Run a small complete experiment.
- Inspect all generated outputs.
- Review UI behavior.
- Check error handling.
- Remove dead code and temporary debugging output.
- Ensure no original chunk is modified.
- Ensure TKS is not modified.
- Create the final README.
- Stop and present the completed project summary.

---

## 19. README Requirements

At the final phase, create a complete `README.md` containing:

- Project title
- Project purpose
- Explanation of cumulative TKS execution
- Clear statement that TKS itself is not incremental
- Architecture overview
- Prerequisites
- Java 25 requirement
- SPMF JAR setup
- Build commands for Windows and Unix-like systems
- Run commands
- Input chunk format
- Optional manifest format
- UI usage instructions
- Metric definitions
- Output-directory structure
- Example experiment
- Testing commands
- Known limitations
- Reproducibility notes
- SPMF attribution
- GPL v3 licensing notice
- Academic citation information
- Troubleshooting section

Explicitly explain:

> Cumulative SPMF-TKS reruns the original TKS implementation from scratch on the complete accumulated sequence database after every incoming chunk. It does not incrementally update TKS's internal data structures.

---

## 20. Acceptance Criteria

The project is complete only when:

1. The application starts successfully with Java 25.
2. The user can select an ordered chunk directory.
3. The user can specify `k`.
4. Each chunk is appended to a disk-based cumulative database.
5. TKS runs from scratch after every append.
6. Each TKS run occurs in a fresh worker JVM.
7. A separate Top-K result file is preserved for every chunk.
8. Per-chunk time and memory are displayed in the UI.
9. Total TKS time and total experiment time are displayed.
10. Maximum peak memory is displayed without incorrectly summing memory.
11. The UI remains responsive during execution.
12. Run Next Chunk, Run All, Cancel, and Reset work correctly.
13. Metrics are saved to CSV and JSON.
14. Tests pass.
15. The original SPMF JAR and TKS algorithm remain unchanged.
16. A complete README is provided.

---


