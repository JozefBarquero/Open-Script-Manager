package com.openscriptmanager.runtime;

import com.openscriptmanager.config.AppLog;
import com.openscriptmanager.models.Script;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Runs scripts on a fixed-minute interval. A tick is skipped while the same script
 * is already running, so a slow script never starts twice.
 */
public final class SchedulerService {

    private static final Logger LOG = AppLog.get(SchedulerService.class);

    private final ScriptRuntimeService runtime;
    private final ScheduledExecutorService executor = Executors.newScheduledThreadPool(1, task -> {
        Thread thread = new Thread(task, "script-scheduler");
        thread.setDaemon(true);
        return thread;
    });
    private final Map<String, ScheduledFuture<?>> tasks = new ConcurrentHashMap<>();

    public SchedulerService(ScriptRuntimeService runtime) {
        this.runtime = runtime;
    }

    public synchronized void reload(List<Script> scripts) {
        tasks.values().forEach(task -> task.cancel(false));
        tasks.clear();
        for (Script script : scripts) {
            if (!script.isHabilitado() || script.getScheduleMinutes() <= 0) {
                continue;
            }
            long minutes = script.getScheduleMinutes();
            ScheduledFuture<?> task = executor.scheduleAtFixedRate(() -> tick(script),
                    minutes, minutes, TimeUnit.MINUTES);
            tasks.put(script.getId(), task);
        }
        LOG.info(() -> "Scheduler recargado con " + tasks.size() + " tareas");
    }

    public synchronized void stop() {
        tasks.values().forEach(task -> task.cancel(false));
        tasks.clear();
    }

    public int activeTasks() {
        return tasks.size();
    }

    private void tick(Script script) {
        if (!script.isHabilitado() || runtime.isRunning(script.getId())) {
            return;
        }
        LOG.info(() -> "Ejecutando por programación: " + script.getTitulo());
        ScriptRuntimeService.StartResult result = runtime.start(script, "SCHEDULER");
        if (result.status() == ScriptRuntimeService.Status.FAILED) {
            LOG.log(Level.WARNING, "Falló la ejecución programada de " + script.getTitulo() + ": " + result.message());
        }
    }
}
