package com.openscriptmanager.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.List;

public final class ScriptRepository {

    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .enable(SerializationFeature.INDENT_OUTPUT)
            .build();

    private final Path file;

    public ScriptRepository(Path file) {
        this.file = file;
    }

    public List<ScriptRecord> load() {
        if (!Files.exists(file)) {
            return List.of();
        }
        try {
            ScriptsFile data = MAPPER.readValue(file.toFile(), ScriptsFile.class);
            if (data.schemaVersion() > ScriptsFile.CURRENT_SCHEMA) {
                throw new DataStoreException("La lista de scripts fue creada por una versión más reciente.");
            }
            return data.scripts();
        } catch (JsonProcessingException e) {
            quarantine();
            throw new DataStoreException("La lista de scripts está dañada. Se guardó una copia y se iniciará vacía.", e);
        } catch (IOException e) {
            throw new DataStoreException("No se pudo leer la lista de scripts: " + file, e);
        }
    }

    public void save(List<ScriptRecord> scripts) {
        try {
            AtomicFiles.backup(file);
            AtomicFiles.write(file, MAPPER.writeValueAsString(new ScriptsFile(ScriptsFile.CURRENT_SCHEMA, scripts)));
        } catch (JsonProcessingException e) {
            throw new DataStoreException("No se pudo serializar la lista de scripts.", e);
        } catch (IOException e) {
            throw new DataStoreException("No se pudo guardar la lista de scripts: " + file, e);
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
