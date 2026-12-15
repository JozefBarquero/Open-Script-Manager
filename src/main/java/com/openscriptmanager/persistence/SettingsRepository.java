package com.openscriptmanager.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.openscriptmanager.config.SettingsRecord;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;

public final class SettingsRepository {

    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .enable(SerializationFeature.INDENT_OUTPUT)
            .build();

    private final Path file;

    public SettingsRepository(Path file) {
        this.file = file;
    }

    public SettingsRecord load() {
        if (!Files.exists(file)) {
            return SettingsRecord.defaults();
        }
        try {
            SettingsRecord record = MAPPER.readValue(file.toFile(), SettingsRecord.class);
            if (record.schemaVersion() > SettingsRecord.CURRENT_SCHEMA) {
                throw new DataStoreException("La configuración fue creada por una versión más reciente de Open Script Manager.");
            }
            return record;
        } catch (JsonProcessingException e) {
            quarantine();
            throw new DataStoreException("La configuración está dañada. Se guardó una copia y se usarán los valores por defecto.", e);
        } catch (IOException e) {
            throw new DataStoreException("No se pudo leer la configuración: " + file, e);
        }
    }

    public void save(SettingsRecord record) {
        try {
            AtomicFiles.backup(file);
            AtomicFiles.write(file, MAPPER.writeValueAsString(record));
        } catch (JsonProcessingException e) {
            throw new DataStoreException("No se pudo serializar la configuración.", e);
        } catch (IOException e) {
            throw new DataStoreException("No se pudo guardar la configuración: " + file, e);
        }
    }

    private void quarantine() {
        try {
            Path broken = file.resolveSibling(file.getFileName() + ".corrupt-" + Instant.now().toEpochMilli());
            Files.move(file, broken, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ignored) {
            // The load error is reported by the caller; quarantine is best effort.
        }
    }
}
