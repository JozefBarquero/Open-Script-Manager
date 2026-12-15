package com.openscriptmanager.runtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.openscriptmanager.config.AppLog;
import com.openscriptmanager.persistence.AtomicFiles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class RunHistoryService {

    private static final Logger LOG = AppLog.get(RunHistoryService.class);
    private static final int MAX_RUNS = 1_000;
    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .enable(SerializationFeature.INDENT_OUTPUT)
            .build();

    private final Path file;
    private final List<RunRecord> runs = new ArrayList<>();

    public RunHistoryService(Path file) {
        this.file = file;
        load();
    }

    public synchronized void add(RunRecord record) {
        runs.add(0, record);
        if (runs.size() > MAX_RUNS) {
            runs.subList(MAX_RUNS, runs.size()).clear();
        }
        save();
    }

    public synchronized List<RunRecord> list(String scriptId, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 500));
        return runs.stream()
                .filter(run -> scriptId == null || scriptId.isBlank() || scriptId.equals(run.scriptId()))
                .limit(safeLimit)
                .toList();
    }

    public synchronized RunRecord find(String runId) {
        return runs.stream()
                .filter(run -> run.runId().equals(runId))
                .findFirst()
                .orElse(null);
    }

    private void load() {
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            RunsFile data = MAPPER.readValue(file.toFile(), RunsFile.class);
            runs.addAll(data.runs());
        } catch (IOException e) {
            LOG.log(Level.WARNING, "No se pudo leer el historial de ejecuciones; se iniciará vacío", e);
        }
    }

    private void save() {
        try {
            AtomicFiles.write(file, MAPPER.writeValueAsString(new RunsFile(1, runs)));
        } catch (IOException e) {
            LOG.log(Level.SEVERE, "No se pudo guardar el historial de ejecuciones", e);
        }
    }

    public record RunsFile(int schemaVersion, List<RunRecord> runs) {
        public RunsFile {
            runs = runs == null ? List.of() : List.copyOf(runs);
        }
    }
}
