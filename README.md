# Cumulative-SPMF-TKS

A Java desktop application for **cumulative Top-K sequential pattern mining** experiments using the original [SPMF](https://www.philippe-fournier-viger.com/spmf/) **TKS** algorithm.

## Purpose

Datasets are often delivered as ordered **chunk** files that simulate sequences arriving over time. This application:

1. Appends each chunk to a growing SPMF sequence database on disk
2. Runs TKS on the **entire** cumulative database after every append
3. Saves a separate Top-K result file and timing/memory metrics for each stage
4. Presents progress in a Swing UI and exports reproducible run artifacts

## Important: TKS is not incremental

> Cumulative SPMF-TKS reruns the original TKS implementation from scratch on the complete accumulated sequence database after every incoming chunk. It does not incrementally update TKS's internal data structures.

Each TKS execution uses a **brand-new** `AlgoTKS` instance in a **fresh worker JVM**. The supplied `libs/spmf.jar` is never modified.

## Architecture overview

```text
UI (Swing)  →  ExperimentRunner  →  CumulativeDatabase (append on disk)
                                 →  WorkerProcessRunner → TksWorkerMain (fresh JVM)
                                                      → AlgoTKS + MemoryLogger (SPMF)
                                 →  ExperimentArtifacts (CSV / JSON / config / log)
```

| Layer | Responsibility |
| --- | --- |
| `ui` | Configuration, Validate / Run Next / Run All / Cancel / Reset, table, summary, log |
| `experiment` | Orchestration, state machine, per-chunk and total metrics |
| `cumulative` | Run directory layout, safe append to `cumulative.spmf` |
| `worker` | Isolated TKS process launch, structured `CSTKS_METRICS=` protocol |
| `input` / `validation` | Chunk discovery, ordering, SPMF line checks, preflight |
| `export` | Incremental `metrics.csv` / `metrics.json`, config, experiment log |

## Prerequisites

- **Java 25** (the supplied SPMF JAR is compiled for class-file major version 69 / Java 25)
- A Gradle-capable environment (the **Gradle Wrapper** is included; no global Gradle install required)
- The supplied **`libs/spmf.jar`** in this repository

Gradle Toolchains (Foojay resolver) can download a JDK 25 automatically if your default JDK is older.

## SPMF JAR setup

Place or keep the authoritative jar at:

```text
libs/spmf.jar
```

Do not silently replace it with another SPMF build. The application records its SHA-256 in every experiment’s `experiment-config.json` / `metrics.json`.

Expected size (this checkout): about 14.9 MB.  
Expected SHA-256 (this checkout):

```text
EF1D054492899ED6EE6565A891628B22AB1CEBFB7935AE53EAEE91FC470E4397
```

## Build

### Windows

```bat
gradlew.bat build
```

### Unix-like systems

```bash
./gradlew build
```

## Run

### Windows

```bat
gradlew.bat run
```

### Unix-like systems

```bash
./gradlew run
```

Optional: pass a non-default jar path as the first argument:

```bat
gradlew.bat run --args="path\to\spmf.jar"
```

## Input chunk format

Chunks are plain-text SPMF **sequence database** files:

- One sequence per non-empty, non-comment line
- Itemsets separated by `-1`
- Sequence terminated by `-2`
- Lines starting with `#`, `%`, or `@` are metadata/comments and are **not** counted as sequences

Example (`sample-data/chunks/chunk_1.txt`):

```text
# comment
1 -1 2 -1 3 -1 -2
1 2 -1 3 -1 -2
2 -1 4 -1 -2
```

A larger example dataset is available under `datasets/e_shop_20_chunks/`.

## Optional manifest format

If `manifest.json` exists in the chunk directory, chunks are processed in that listed order. Otherwise, **natural numeric filename ordering** is used (`chunk_2.txt` before `chunk_10.txt`).

Example:

```json
{
  "chunks": [
    "chunk_001.txt",
    "chunk_002.txt",
    "chunk_003.txt"
  ]
}
```

## UI usage

1. Set **SPMF JAR path** (default `libs/spmf.jar`)
2. Set **Chunk directory** (e.g. `sample-data/chunks` or `datasets/e_shop_20_chunks`)
3. Set **Output (runs) directory** (default `runs`)
4. Set **k** (Top-K)
5. Optionally enable advanced TKS parameters and a worker **Max heap** (e.g. `512m`, `1g`)
6. Click **Validate**
7. Use **Run Next Chunk** (one step) or **Run All** (remaining chunks)
8. Use **Cancel** to stop scheduling and terminate the active worker
9. Use **Reset** to clear UI state for a new experiment (previous run folders on disk are kept)
10. When finished, use **Open Run Directory** from the Summary section

File append, TKS, and process waiting never run on the Swing Event Dispatch Thread.

## Metric definitions

| Metric | Meaning |
| --- | --- |
| Append time | Time to append the current chunk to `cumulative.spmf` |
| TKS execution time | Time inside the worker around `AlgoTKS.runAlgorithm(...)` only |
| Worker wall-clock time | Parent-measured process lifetime (includes JVM startup) |
| End-to-end chunk time | From start of append until worker metrics are received |
| Total TKS time | Sum of successful per-chunk TKS execution times |
| Total experiment time | Wall-clock from first chunk start until final completion/failure/cancel |
| Peak memory | SPMF `MemoryLogger` peak heap **estimate** (MB), labeled as such — **not** OS RSS |
| Max peak memory | Maximum of per-chunk peak memory values (**never** a sum) |

## Output-directory structure

Each experiment creates a new folder:

```text
runs/yyyy-MM-dd_HH-mm-ss/
├── cumulative.spmf
├── experiment-config.json
├── experiment.log
├── metrics.csv
├── metrics.json
└── outputs/
    ├── tks_after_chunk_001.txt
    ├── tks_after_chunk_002.txt
    └── ...
```

CSV and JSON are updated **after every chunk** so partial results survive a later failure.

## Example experiment

```bat
gradlew.bat run
```

In the UI:

- Chunk directory: `sample-data/chunks`
- Output directory: `runs`
- k: `2`
- Max heap: `256m`
- Validate → Run All

You should see two successful rows, two output files under `outputs/`, and a `COMPLETED` summary. A checked-in sample run from final QA lived at `runs/` locally (generated artifacts are gitignored).

## Testing

### Windows

```bat
gradlew.bat test
```

### Unix-like systems

```bash
./gradlew test
```

Coverage includes ordering, validation, cumulative append, worker protocol, experiment state/cancellation, Swing controller seams, and incremental export. Real-`AlgoTKS` integration tests skip with a clear reason if the jar or Java version is incompatible.

## Known limitations

- TKS is re-executed from scratch each time; runtime and memory grow with the cumulative database
- Peak memory is SPMF’s heap estimate, not full process RSS
- Only TKS options present in the supplied jar are exposed
- Chunks must already be valid SPMF sequence files (this tool does not convert from other formats)
- Cancellation kills the worker process; the in-flight chunk is marked cancelled (completed chunks are kept)

## Reproducibility notes

Every run records:

- Application version and git commit (when available)
- SPMF JAR path, size, and SHA-256
- Java vendor/version, OS, available processors
- JVM arguments (identical for every chunk in a run)
- TKS parameters and `k`
- Ordered chunk list with file sizes and SHA-256 checksums
- Start/end timestamps and final state

Use the same chunk order and JVM settings for comparable experiments.

## SPMF attribution

This project uses the **SPMF** data-mining library by Philippe Fournier-Viger and collaborators:

- Website: https://www.philippe-fournier-viger.com/spmf/
- Algorithm used: **TKS** (`ca.pfv.spmf.algorithms.sequentialpatterns.spam.AlgoTKS`)
- Memory utility: `ca.pfv.spmf.tools.MemoryLogger`

Please cite SPMF / TKS according to the authors’ published guidance when using results in academic work. A common SPMF citation starting point is:

> Fournier-Viger, P. et al. The SPMF Open-Source Data Mining Library Version 2. In *Machine Learning and Knowledge Discovery in Databases (ECML PKDD 2016)*.

Also cite the original TKS paper as recommended on the SPMF documentation pages for that algorithm.

## Licensing notice (GPL v3)

The supplied `libs/spmf.jar` is distributed under the **GNU General Public License v3**. Copyright and license information inside that JAR must be preserved.

Because this application loads and executes SPMF classes, redistribution of binaries that include or depend on SPMF is subject to GPL v3 obligations. Review the SPMF license text bundled in the JAR before distributing this project.

## Troubleshooting

| Problem | What to try |
| --- | --- |
| “Incompatible Java runtime” | Use Java 25+ (or let Gradle toolchains download JDK 25) |
| Missing `libs/spmf.jar` | Restore the supplied jar; do not substitute a different SPMF build |
| Validation fails on sequences | Ensure lines end with `-2`; comments must start with `#`, `%`, or `@` |
| Empty chunk directory | Add `.txt` chunk files or a valid `manifest.json` |
| Worker / TKS failure | Check `experiment.log` and worker stderr lines in the UI log |
| Out of memory | Increase Max heap (e.g. `1g`); keep it constant for the whole experiment |
| UI appears frozen | Confirm you are on a recent build; heavy work should run off the EDT |
| Cannot open run folder | Use the path shown in Summary and open it in the OS file manager |

## Project layout (high level)

```text
Cumulative-SPMF-TKS/
├── libs/spmf.jar
├── sample-data/chunks/
├── datasets/                  (optional larger examples)
├── src/main/java/com/cumulativespmftks/
├── src/test/java/...
├── runs/                      (generated; gitignored contents)
├── gradlew / gradlew.bat
├── build.gradle
└── README.md
```
