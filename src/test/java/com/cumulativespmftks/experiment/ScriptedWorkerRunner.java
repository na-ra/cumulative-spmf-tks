package com.cumulativespmftks.experiment;

import com.cumulativespmftks.worker.WorkerLaunchConfig;
import com.cumulativespmftks.worker.WorkerMetrics;
import com.cumulativespmftks.worker.WorkerProcessResult;
import com.cumulativespmftks.worker.WorkerRequest;
import com.cumulativespmftks.worker.WorkerRunner;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Test double for {@link WorkerRunner} that returns pre-scripted results instantly
 * instead of launching a real worker process. Lets {@link ExperimentRunner}'s
 * state-machine, metrics bookkeeping, and cancellation logic be tested fast and
 * deterministically without needing the real SPMF jar for every scenario.
 */
final class ScriptedWorkerRunner implements WorkerRunner {

    private final List<Function<WorkerRequest, WorkerProcessResult>> script;
    private final AtomicInteger callCount = new AtomicInteger();

    ScriptedWorkerRunner(List<Function<WorkerRequest, WorkerProcessResult>> script) {
        this.script = script;
    }

    @Override
    public WorkerProcessResult run(WorkerRequest request, WorkerLaunchConfig config, Path workingDirectory,
            Consumer<Process> onProcessStarted) {
        onProcessStarted.accept(null);
        int index = callCount.getAndIncrement();
        if (index >= script.size()) {
            throw new IllegalStateException("ScriptedWorkerRunner received more calls (" + (index + 1)
                    + ") than scripted results (" + script.size() + ").");
        }
        return script.get(index).apply(request);
    }

    int callCount() {
        return callCount.get();
    }

    static WorkerProcessResult success(int patternCount, long tksMillis, double peakMemoryMb, String outputPath) {
        WorkerMetrics metrics = new WorkerMetrics(WorkerMetrics.Status.SUCCESS, tksMillis, peakMemoryMb, patternCount,
                outputPath, null);
        return new WorkerProcessResult(0, metrics, List.of(), List.of(), tksMillis + 50);
    }

    static WorkerProcessResult failure(String errorMessage) {
        WorkerMetrics metrics = new WorkerMetrics(WorkerMetrics.Status.FAILURE, 0, 0.0, 0, null, errorMessage);
        return new WorkerProcessResult(1, metrics, List.of(), List.of("stack trace line"), 10);
    }
}
