package com.cumulativespmftks.worker;

import java.io.IOException;
import java.nio.file.Path;
import java.util.function.Consumer;

/**
 * Abstraction over "launch a worker process and get back its result".
 *
 * <p>Experiment orchestration depends on this interface rather than
 * {@link WorkerProcessRunner} directly, so its state-machine and cancellation logic
 * can be tested against a fake/instrumented worker without needing the real SPMF
 * jar or a real TKS execution for every scenario.
 */
public interface WorkerRunner {

    /**
     * @param onProcessStarted invoked with the started {@link Process} as soon as it
     *                         is available, so a caller can retain a reference for
     *                         cancellation (e.g. {@code Process#destroyForcibly()})
     *                         while this call is still blocked waiting for it to exit.
     */
    WorkerProcessResult run(WorkerRequest request, WorkerLaunchConfig config, Path workingDirectory,
            Consumer<Process> onProcessStarted) throws IOException, InterruptedException;
}
