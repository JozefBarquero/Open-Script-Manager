package com.openscriptmanager.runtime;

import com.openscriptmanager.config.AppLog;
import com.openscriptmanager.config.AppPaths;
import com.openscriptmanager.models.Script;
import com.openscriptmanager.platform.NotificationService;
import com.openscriptmanager.utils.ConfigManager;
import javafx.application.Platform;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Owns every process started by the application. The UI and the API must use this service
 * instead of touching ProcessBuilder directly so start/stop stays idempotent.
 */
public final class ScriptRuntimeService {

    public enum Status {
        STARTED,
        ALREADY_RUNNING,
        DISABLED,
        FAILED
    }

    public record StartResult(Status status, String message) {
        public boolean started() {
            return status == Status.STARTED;
        }
    }

    private static final Logger LOG = AppLog.get(ScriptRuntimeService.class);
    private static final ScheduledExecutorService TIMEOUTS = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "script-timeouts");
        thread.setDaemon(true);
        return thread;
    });
    private final Map<String, RunningProcess> running = new ConcurrentHashMap<>();
    private final Map<String, Integer> lastExitCodes = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> consecutiveFailures = new ConcurrentHashMap<>();
    private final Map<String, ScheduledFuture<?>> pendingRestarts = new ConcurrentHashMap<>();
    private final java.util.Set<String> starting = ConcurrentHashMap.newKeySet();
    private final List<Consumer<ScriptEvent>> listeners = new CopyOnWriteArrayList<>();
    private final LogService logService;
    private final InterpreterResolver interpreterResolver;
    private final RunHistoryService history;
    private final java.util.function.Consumer<Runnable> uiExecutor;
    private final RunningProcessRegistry processRegistry;

    public ScriptRuntimeService(LogService logService, InterpreterResolver interpreterResolver,
                                RunHistoryService history, java.util.function.Consumer<Runnable> uiExecutor) {
        this(logService, interpreterResolver, history, uiExecutor, RunningProcessRegistry.inMemory());
    }

    public ScriptRuntimeService(LogService logService, InterpreterResolver interpreterResolver,
                                RunHistoryService history, java.util.function.Consumer<Runnable> uiExecutor,
                                RunningProcessRegistry processRegistry) {
        this.logService = logService;
        this.interpreterResolver = interpreterResolver;
        this.history = history;
        this.uiExecutor = uiExecutor;
        this.processRegistry = processRegistry;
    }

    public StartResult start(Script script) {
        return start(script, "UI");
    }

    public StartResult start(Script script, String trigger) {
        if (!script.isHabilitado()) {
            return new StartResult(Status.DISABLED, "El script está deshabilitado.");
        }
        String id = script.getId();
        if (!"RESTART".equals(trigger)) {
            cancelPendingRestart(id);
            consecutiveFailures.remove(id);
        }
        if (running.containsKey(id) || !starting.add(id)) {
            return new StartResult(Status.ALREADY_RUNNING, "El script ya se está ejecutando.");
        }

        String runId = UUID.randomUUID().toString();
        Instant startedAt = Instant.now();
        try {
            InterpreterResolver.LaunchSpec spec = interpreterResolver.resolve(script);
            Path logFile = logService.createLogFile(script);
            ProcessBuilder builder = new ProcessBuilder(spec.command());
            builder.directory(spec.workingDirectory().toFile());
            builder.redirectErrorStream(true);
            builder.environment().put("PYTHONUNBUFFERED", "1");
            builder.environment().putAll(spec.environment());
            builder.environment().put("OSM_RUN_ID", runId);
            builder.environment().put("OSM_SCRIPT_ID", script.getId());

            Process process = builder.start();
            processRegistry.add(script.getId(), runId, process.pid(), startedAt.toString());
            RunningProcess runningProcess = new RunningProcess(
                    script, process, logFile, runId, trigger, startedAt);
            running.put(id, runningProcess);
            script.setProcess(process);
            logService.attach(process, logFile, script.getId());

            if (script.getTimeoutSeconds() > 0) {
                runningProcess.timeout = TIMEOUTS.schedule(() -> {
                    runningProcess.timedOut.set(true);
                    LOG.warning(() -> "[" + script.getTitulo() + "] excedió el tiempo límite de "
                            + script.getTimeoutSeconds() + " s");
                    terminate(runningProcess.process);
                }, script.getTimeoutSeconds(), TimeUnit.SECONDS);
            }

            uiExecutor.accept(() -> {
                script.setEnEjecucion(true);
                script.setPid(process.pid());
                script.setLogFilePath(logFile.toString());
            });
            publish(new ScriptEvent("STARTED", id, "RUNNING", runId, Instant.now().toString(), null));
            process.onExit().thenAccept(processHandle -> finish(runningProcess, processHandle.exitValue()));
            return new StartResult(Status.STARTED, "Script iniciado.");
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.SEVERE, "No se pudo iniciar el script " + script.getTitulo(), e);
            String message = e.getMessage() == null ? e.toString() : e.getMessage();
            history.add(new RunRecord(runId, script.getId(), script.getTitulo(), trigger,
                    startedAt.toString(), Instant.now().toString(), null, "", false, message));
            publish(new ScriptEvent("FAILED", id, "IDLE", runId, Instant.now().toString(), null));
            return new StartResult(Status.FAILED, message);
        } finally {
            starting.remove(id);
        }
    }

    public boolean stop(Script script) {
        cancelPendingRestart(script.getId());
        RunningProcess runningProcess = running.get(script.getId());
        if (runningProcess == null) {
            return false;
        }
        publish(new ScriptEvent("STOPPING", script.getId(), "STOPPING", runningProcess.runId,
                Instant.now().toString(), null));
        runningProcess.stoppedByUser = true;
        Thread.startVirtualThread(() -> terminate(runningProcess.process));
        return true;
    }

    public boolean toggle(Script script) {
        return toggle(script, "UI");
    }

    public boolean toggle(Script script, String trigger) {
        if (isRunning(script.getId())) {
            stop(script);
            return false;
        }
        return start(script, trigger).started();
    }

    public StartResult restart(Script script, String trigger) {
        cancelPendingRestart(script.getId());
        RunningProcess runningProcess = running.get(script.getId());
        if (runningProcess != null) {
            runningProcess.stoppedByUser = true;
            terminate(runningProcess.process);
            waitUntilStopped(script.getId(), 8);
        }
        return start(script, trigger);
    }

    public boolean isRunning(String scriptId) {
        return running.containsKey(scriptId);
    }

    public int runningCount() {
        return running.size();
    }

    public Integer lastExitCode(String scriptId) {
        return lastExitCodes.get(scriptId);
    }

    public Optional<RunningProcessInfo> currentRun(String scriptId) {
        RunningProcess process = running.get(scriptId);
        if (process == null) {
            return Optional.empty();
        }
        return Optional.of(new RunningProcessInfo(process.runId, process.script.getId(),
                process.startedAt.toString(), process.process.pid(), process.logFile.toString()));
    }

    public LogService logs() {
        return logService;
    }

    public RunHistoryService history() {
        return history;
    }

    public void addListener(Consumer<ScriptEvent> listener) {
        listeners.add(listener);
    }

    public void removeListener(Consumer<ScriptEvent> listener) {
        listeners.remove(listener);
    }

    private void publish(ScriptEvent event) {
        for (Consumer<ScriptEvent> listener : listeners) {
            try {
                listener.accept(event);
            } catch (RuntimeException e) {
                LOG.log(Level.FINE, "Un listener de eventos falló", e);
            }
        }
    }

    public void stopAll() {
        cancelAllPendingRestarts();
        List<RunningProcess> processes = List.copyOf(running.values());
        for (RunningProcess process : processes) {
            process.stoppedByUser = true;
        }
        if (processes.isEmpty()) {
            return;
        }
        List<CompletableFuture<Void>> terminations = processes.stream()
                .map(process -> CompletableFuture.runAsync(() -> terminate(process.process)))
                .toList();
        try {
            CompletableFuture.allOf(terminations.toArray(CompletableFuture[]::new))
                    .orTimeout(8, TimeUnit.SECONDS)
                    .join();
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Algunos procesos no terminaron a tiempo", e);
        }
        waitForRunningToFinish(5);
    }

    public void cleanupOrphans() {
        for (RunningProcessRegistry.Entry entry : processRegistry.entries()) {
            ProcessHandle handle = ProcessHandle.of(entry.pid()).orElse(null);
            if (handle == null || !handle.isAlive()) {
                processRegistry.remove(entry.runId());
                continue;
            }
            if (isMarkerMatch(entry)) {
                LOG.warning(() -> "Terminando proceso huérfano del script " + entry.scriptId() + " (pid " + entry.pid() + ")");
                terminateHandle(handle);
                processRegistry.remove(entry.runId());
            } else {
                LOG.warning(() -> "El pid " + entry.pid() + " fue reutilizado por otro proceso; se omite");
                processRegistry.remove(entry.runId());
            }
        }
    }

    private boolean isMarkerMatch(RunningProcessRegistry.Entry entry) {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (!os.contains("linux")) {
            return false;
        }
        return readProcEnviron(entry.pid()).contains("OSM_RUN_ID=" + entry.runId());
    }

    private String readProcEnviron(long pid) {
        try {
            byte[] bytes = Files.readAllBytes(Path.of("/proc", String.valueOf(pid), "environ"));
            StringBuilder builder = new StringBuilder(bytes.length);
            for (byte value : bytes) {
                builder.append(value == 0 ? ' ' : (char) value);
            }
            return builder.toString();
        } catch (IOException e) {
            return "";
        }
    }

    private void terminateHandle(ProcessHandle handle) {
        List<ProcessHandle> descendants = handle.descendants().toList();
        descendants.forEach(ProcessHandle::destroy);
        handle.destroy();
        try {
            if (!handle.onExit().get(5, TimeUnit.SECONDS).isAlive()) {
                return;
            }
        } catch (Exception e) {
            LOG.log(Level.FINE, "No se pudo esperar la terminación del proceso huérfano", e);
        }
        descendants.forEach(ProcessHandle::destroyForcibly);
        handle.destroyForcibly();
    }

    private void finish(RunningProcess runningProcess, int exitCode) {
        if (runningProcess.timeout != null) {
            runningProcess.timeout.cancel(false);
        }
        lastExitCodes.put(runningProcess.script.getId(), exitCode);
        LOG.info(() -> "[" + runningProcess.script.getTitulo() + "] finalizado con código " + exitCode);
        history.add(new RunRecord(
                runningProcess.runId,
                runningProcess.script.getId(),
                runningProcess.script.getTitulo(),
                runningProcess.trigger,
                runningProcess.startedAt.toString(),
                Instant.now().toString(),
                exitCode,
                runningProcess.logFile.toString(),
                runningProcess.timedOut.get(),
                null));
        publish(new ScriptEvent("FINISHED", runningProcess.script.getId(), "IDLE", runningProcess.runId,
                Instant.now().toString(), exitCode));
        if (ConfigManager.notificaciones) {
            String message = runningProcess.timedOut.get()
                    ? "Tiempo límite excedido"
                    : exitCode == 0 ? "Finalizado correctamente" : "Finalizó con código " + exitCode;
            NotificationService.notify(runningProcess.script.getTitulo(), message);
        }
        maybeRestartOnFailure(runningProcess, exitCode);
        try {
            uiExecutor.accept(() -> {
                runningProcess.script.setEnEjecucion(false);
                runningProcess.script.setPid(-1);
                runningProcess.script.setProcess(null);
            });
        } finally {
            running.remove(runningProcess.script.getId(), runningProcess);
            processRegistry.remove(runningProcess.runId);
        }
    }

    private void maybeRestartOnFailure(RunningProcess runningProcess, int exitCode) {
        Script script = runningProcess.script;
        if (exitCode == 0) {
            consecutiveFailures.remove(script.getId());
            return;
        }
        if (!script.isRestartOnFailure() || !script.isHabilitado()
                || runningProcess.timedOut.get() || runningProcess.stoppedByUser) {
            return;
        }
        AtomicInteger counter = consecutiveFailures.computeIfAbsent(script.getId(), key -> new AtomicInteger());
        int failures = counter.incrementAndGet();
        if (failures > 3) {
            consecutiveFailures.remove(script.getId());
            return;
        }
        LOG.warning(() -> "Reintentando " + script.getTitulo() + " (fallo " + failures + "/3)");
        String scriptId = script.getId();
        ScheduledFuture<?> future = TIMEOUTS.schedule(() -> {
            pendingRestarts.remove(scriptId);
            if (!script.isRestartOnFailure() || !script.isHabilitado()) {
                consecutiveFailures.remove(scriptId);
                return;
            }
            start(script, "RESTART");
        }, 3, TimeUnit.SECONDS);
        pendingRestarts.put(scriptId, future);
    }

    private void cancelPendingRestart(String scriptId) {
        ScheduledFuture<?> future = pendingRestarts.remove(scriptId);
        if (future != null) {
            future.cancel(false);
        }
    }

    private void cancelAllPendingRestarts() {
        pendingRestarts.values().forEach(future -> future.cancel(false));
        pendingRestarts.clear();
    }

    private void waitForRunningToFinish(long seconds) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        while (!running.isEmpty() && System.nanoTime() < deadline) {
            try {
                Thread.sleep(25);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void terminate(Process process) {
        List<ProcessHandle> descendants = process.descendants().toList();
        descendants.forEach(ProcessHandle::destroy);
        process.destroy();
        try {
            if (!process.waitFor(5, TimeUnit.SECONDS)) {
                descendants.forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
                process.waitFor(2, TimeUnit.SECONDS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
        }
    }

    private void waitUntilStopped(String scriptId, int seconds) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        while (running.containsKey(scriptId) && System.nanoTime() < deadline) {
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    public record RunningProcessInfo(String runId, String scriptId, String startedAt, long pid, String logFile) {
    }

    public record ScriptEvent(String type, String scriptId, String state, String runId,
                              String timestamp, Integer exitCode) {
    }

    private static final class RunningProcess {
        private final Script script;
        private final Process process;
        private final Path logFile;
        private final String runId;
        private final String trigger;
        private final Instant startedAt;
        private final AtomicBoolean timedOut = new AtomicBoolean(false);
        private volatile boolean stoppedByUser;
        private volatile ScheduledFuture<?> timeout;

        private RunningProcess(Script script, Process process, Path logFile, String runId,
                               String trigger, Instant startedAt) {
            this.script = script;
            this.process = process;
            this.logFile = logFile;
            this.runId = runId;
            this.trigger = trigger;
            this.startedAt = startedAt;
        }
    }
}
