package com.openscriptmanager.runtime;

import com.openscriptmanager.models.Script;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SchedulerServiceTest {

    @TempDir
    Path temporaryDirectory;

    private SchedulerService scheduler;

    @AfterEach
    void stopScheduler() {
        if (scheduler != null) {
            scheduler.stop();
        }
    }

    private SchedulerService newScheduler() {
        ScriptRuntimeService runtime = new ScriptRuntimeService(
                new LogService(temporaryDirectory.resolve("logs")),
                new InterpreterResolver(),
                new RunHistoryService(temporaryDirectory.resolve("runs.json")),
                Runnable::run);
        return new SchedulerService(runtime);
    }

    @Test
    void schedulesOnlyEnabledScriptsWithAPositiveInterval() {
        scheduler = newScheduler();
        Script scheduled = new Script("Scheduled", "", "/tmp/scheduled.sh");
        scheduled.setScheduleMinutes(5);
        Script disabled = new Script("Disabled", "", "/tmp/disabled.sh");
        disabled.setScheduleMinutes(5);
        disabled.setHabilitado(false);
        Script manual = new Script("Manual", "", "/tmp/manual.sh");

        scheduler.reload(List.of(scheduled, disabled, manual));

        assertThat(scheduler.activeTasks()).isEqualTo(1);
    }

    @Test
    void clearsTasksWhenReloadedWithAnEmptyList() {
        scheduler = newScheduler();
        Script scheduled = new Script("Scheduled", "", "/tmp/scheduled.sh");
        scheduled.setScheduleMinutes(1);
        scheduler.reload(List.of(scheduled));

        scheduler.reload(List.of());

        assertThat(scheduler.activeTasks()).isZero();
    }
}
