package com.openscriptmanager.runtime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RunHistoryServiceTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void storesRunsNewestFirstAndReloadsThem() {
        Path file = temporaryDirectory.resolve("runs.json");
        RunHistoryService history = new RunHistoryService(file);
        RunRecord first = run("run-1", "script-1", "0");
        RunRecord second = run("run-2", "script-2", "1");

        history.add(first);
        history.add(second);

        assertThat(history.list(null, 10)).containsExactly(second, first);
        assertThat(history.list("script-1", 10)).containsExactly(first);
        assertThat(new RunHistoryService(file).find("run-2")).isEqualTo(second);
    }

    @Test
    void limitsTheRequestedAmount() {
        RunHistoryService history = new RunHistoryService(temporaryDirectory.resolve("runs.json"));
        for (int index = 0; index < 5; index++) {
            history.add(run("run-" + index, "script-1", String.valueOf(index)));
        }

        assertThat(history.list("script-1", 2)).hasSize(2);
        assertThat(history.list(null, 500)).hasSize(5);
    }

    private RunRecord run(String runId, String scriptId, String exitCode) {
        return new RunRecord(runId, scriptId, "Task", "TEST", "2026-12-09T10:00:00Z",
                "2026-12-09T10:00:01Z", Integer.parseInt(exitCode), "/tmp/log", false, null);
    }
}
