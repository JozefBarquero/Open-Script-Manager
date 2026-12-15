package com.openscriptmanager.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openscriptmanager.config.AppLog;
import com.openscriptmanager.config.AppPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermission;
import java.time.Instant;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class AuditLog {

    private static final Logger LOG = AppLog.get(AuditLog.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private AuditLog() {
    }

    public static synchronized void record(String action, String scriptId, String remote, String result) {
        Path file = AppPaths.stateDir().resolve("audit.jsonl");
        try {
            Files.createDirectories(file.getParent());
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("timestamp", Instant.now().toString());
            entry.put("action", action);
            entry.put("scriptId", scriptId);
            entry.put("remote", remote);
            entry.put("result", result);
            Files.writeString(file, MAPPER.writeValueAsString(entry) + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            harden(file);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "No se pudo escribir la auditoría", e);
        }
    }

    private static void harden(Path file) {
        try {
            Files.setPosixFilePermissions(file, EnumSet.of(
                    PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE));
        } catch (UnsupportedOperationException ignored) {
            // Non-POSIX file systems keep their platform permissions.
        } catch (IOException e) {
            LOG.log(Level.FINE, "No se pudieron ajustar los permisos de auditoría", e);
        }
    }
}
