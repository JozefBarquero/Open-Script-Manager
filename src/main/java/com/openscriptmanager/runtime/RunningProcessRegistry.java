package com.openscriptmanager.runtime;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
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
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Tracks the processes started by this application across sessions so a crash
 * does not leave orphan scripts running. When the file is null the registry is
 * memory-only (used by tests).
 */
public final class RunningProcessRegistry {

    private static final Logger LOG = AppLog.get(RunningProcessRegistry.class);
    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .enable(SerializationFeature.INDENT_OUTPUT)
            .build();

    private final Path file;
    private final Set<Entry> entries = ConcurrentHashMap.newKeySet();

    public RunningProcessRegistry(Path file) {
        this.file = file;
        load();
    }

    public static RunningProcessRegistry inMemory() {
        return new RunningProcessRegistry(null);
    }

    public synchronized void add(String scriptId, String runId, long pid, String startedAt) {
        entries.add(new Entry(scriptId, runId, pid, startedAt));
        save();
    }

    public synchronized void remove(String runId) {
        entries.removeIf(entry -> entry.runId().equals(runId));
        save();
    }

    public synchronized List<Entry> entries() {
        return List.copyOf(entries);
    }

    private void load() {
        if (file == null || !Files.isRegularFile(file)) {
            return;
        }
        try {
            EntriesFile data = MAPPER.readValue(file.toFile(), EntriesFile.class);
            entries.addAll(data.entries());
        } catch (IOException e) {
            LOG.log(Level.WARNING, "No se pudo leer el registro de procesos en ejecución", e);
        }
    }

    private void save() {
        if (file == null) {
            return;
        }
        try {
            AtomicFiles.write(file, MAPPER.writeValueAsString(new EntriesFile(List.copyOf(entries))));
        } catch (IOException e) {
            LOG.log(Level.SEVERE, "No se pudo guardar el registro de procesos en ejecución", e);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Entry(String scriptId, String runId, long pid, String startedAt) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record EntriesFile(List<Entry> entries) {
        private EntriesFile {
            entries = entries == null ? List.of() : entries;
        }
    }
}
