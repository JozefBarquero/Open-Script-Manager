package com.openscriptmanager.runtime;

import com.openscriptmanager.models.Script;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ScriptRuntimeServiceTest {

    @TempDir
    Path temporaryDirectory;

    private ScriptRuntimeService runtime;

    @AfterEach
    void stopEverything() {
        if (runtime != null) {
            runtime.stopAll();
        }
    }

    @Test
    void startsAValidScriptAndCapturesItsLog() throws Exception {
        runtime = new ScriptRuntimeService(
                new LogService(temporaryDirectory.resolve("logs")),
                new InterpreterResolver(),
                new RunHistoryService(temporaryDirectory.resolve("runs.json")),
                Runnable::run);
        Script script = script("echo started; sleep 5");

        ScriptRuntimeService.StartResult result = runtime.start(script);

        assertThat(result.status()).isEqualTo(ScriptRuntimeService.Status.STARTED);
        assertThat(runtime.isRunning(script.getId())).isTrue();
        assertThat(script.isEnEjecucion()).isTrue();
        await(() -> logContains(script, "started"), Duration.ofSeconds(5));
        runtime.stop(script);
        await(() -> !runtime.isRunning(script.getId()), Duration.ofSeconds(8));
        assertThat(script.isEnEjecucion()).isFalse();
        assertThat(runtime.lastExitCode(script.getId())).isNotNull();
    }

    @Test
    void rejectsStartingTheSameScriptTwice() throws Exception {
        runtime = new ScriptRuntimeService(
                new LogService(temporaryDirectory.resolve("logs")),
                new InterpreterResolver(),
                new RunHistoryService(temporaryDirectory.resolve("runs.json")),
                Runnable::run);
        Script script = script("sleep 5");

        assertThat(runtime.start(script).status()).isEqualTo(ScriptRuntimeService.Status.STARTED);
        assertThat(runtime.start(script).status()).isEqualTo(ScriptRuntimeService.Status.ALREADY_RUNNING);
    }

    @Test
    void stopsScriptsThatExceedTheirTimeout() throws Exception {
        runtime = new ScriptRuntimeService(
                new LogService(temporaryDirectory.resolve("logs")),
                new InterpreterResolver(),
                new RunHistoryService(temporaryDirectory.resolve("runs.json")),
                Runnable::run);
        Script script = script("sleep 10");
        script.setTimeoutSeconds(1);

        assertThat(runtime.start(script).status()).isEqualTo(ScriptRuntimeService.Status.STARTED);
        await(() -> !runtime.isRunning(script.getId()), Duration.ofSeconds(7));

        assertThat(script.isEnEjecucion()).isFalse();
        assertThat(runtime.history().list(script.getId(), 1))
                .singleElement()
                .satisfies(run -> assertThat(run.timedOut()).isTrue());
    }

    @Test
    void appliesEnvironmentVariablesToTheProcess() throws Exception {
        runtime = new ScriptRuntimeService(
                new LogService(temporaryDirectory.resolve("logs")),
                new InterpreterResolver(),
                new RunHistoryService(temporaryDirectory.resolve("runs.json")),
                Runnable::run);
        Script script = script("echo \"$MY_VAR\"; sleep 2");
        script.getEntorno().put("MY_VAR", "hello-env");

        assertThat(runtime.start(script).status()).isEqualTo(ScriptRuntimeService.Status.STARTED);
        await(() -> logContains(script, "hello-env"), Duration.ofSeconds(5));
    }

    @Test
    void restartsOnFailureUpToThreeTimes() throws Exception {
        runtime = new ScriptRuntimeService(
                new LogService(temporaryDirectory.resolve("logs")),
                new InterpreterResolver(),
                new RunHistoryService(temporaryDirectory.resolve("runs.json")),
                Runnable::run);
        Script script = script("exit 1");
        script.setRestartOnFailure(true);

        assertThat(runtime.start(script).status()).isEqualTo(ScriptRuntimeService.Status.STARTED);
        await(() -> runtime.history().list(script.getId(), 10).size() >= 2, Duration.ofSeconds(10));
        script.setRestartOnFailure(false);
    }

    @Test
    @EnabledOnOs(OS.LINUX)
    void cleansUpOrphanProcessesFromAPreviousSession() throws Exception {
        Path registryFile = temporaryDirectory.resolve("running.json");
        ScriptRuntimeService first = new ScriptRuntimeService(
                new LogService(temporaryDirectory.resolve("logs")),
                new InterpreterResolver(),
                new RunHistoryService(temporaryDirectory.resolve("runs.json")),
                Runnable::run,
                new RunningProcessRegistry(registryFile));
        Script script = script("sleep 30");
        assertThat(first.start(script).status()).isEqualTo(ScriptRuntimeService.Status.STARTED);
        long pid = first.currentRun(script.getId()).orElseThrow().pid();
        assertThat(ProcessHandle.of(pid).map(ProcessHandle::isAlive)).contains(true);

        RunningProcessRegistry reloaded = new RunningProcessRegistry(registryFile);
        assertThat(reloaded.entries()).hasSize(1);
        ScriptRuntimeService second = new ScriptRuntimeService(
                new LogService(temporaryDirectory.resolve("logs2")),
                new InterpreterResolver(),
                new RunHistoryService(temporaryDirectory.resolve("runs2.json")),
                Runnable::run,
                reloaded);
        second.cleanupOrphans();

        await(() -> ProcessHandle.of(pid).map(handle -> !handle.isAlive()).orElse(true), Duration.ofSeconds(8));
        first.stopAll();
    }

    @Test
    void refusesDisabledScripts() throws IOException {        runtime = new ScriptRuntimeService(
                new LogService(temporaryDirectory.resolve("logs")),
                new InterpreterResolver(),
                new RunHistoryService(temporaryDirectory.resolve("runs.json")),
                Runnable::run);
        Script script = script("echo never");
        script.setHabilitado(false);

        assertThat(runtime.start(script).status()).isEqualTo(ScriptRuntimeService.Status.DISABLED);
        assertThat(runtime.isRunning(script.getId())).isFalse();
    }

    private Script script(String body) throws IOException {
        Path file = Files.writeString(temporaryDirectory.resolve("task-" + System.nanoTime() + ".sh"), body);
        return new Script("Task", "Runtime test", file.toString());
    }

    private boolean logContains(Script script, String text) {
        List<String> lines = runtime.logs().tail(script.getId(), 100);
        return lines.stream().anyMatch(line -> line.contains(text));
    }

    private void await(Check check, Duration timeout) throws InterruptedException {
        Instant deadline = Instant.now().plus(timeout);
        while (Instant.now().isBefore(deadline)) {
            if (check.ok()) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("Condition was not met within " + timeout);
    }

    @FunctionalInterface
    private interface Check {
        boolean ok();
    }
}
