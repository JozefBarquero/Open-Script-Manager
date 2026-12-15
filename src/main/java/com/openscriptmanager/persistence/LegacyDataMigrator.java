package com.openscriptmanager.persistence;

import com.openscriptmanager.config.AppPaths;
import com.openscriptmanager.config.SettingsRecord;
import com.openscriptmanager.security.ContentHasher;
import com.openscriptmanager.security.PathGuard;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Converts the legacy pipe-delimited files into the current JSON model.
 * Legacy data is copied, never removed, so a failed migration is recoverable.
 */
public final class LegacyDataMigrator {

    private final List<String> warnings = new ArrayList<>();

    public Optional<SettingsRecord> settingsIfNeeded() {
        if (Files.exists(AppPaths.settingsFile()) || !Files.exists(AppPaths.legacyConfigFile())) {
            return Optional.empty();
        }
        SettingsRecord settings = readLegacySettings();
        return Optional.of(settings);
    }

    public Optional<List<ScriptRecord>> scriptsIfNeeded() {
        if (Files.exists(AppPaths.scriptsFile()) || !Files.exists(AppPaths.legacyScriptsFile())) {
            return Optional.empty();
        }
        List<ScriptRecord> scripts = readLegacyScripts();
        return Optional.of(scripts);
    }

    public List<String> warnings() {
        return List.copyOf(warnings);
    }

    private SettingsRecord readLegacySettings() {
        boolean darkMode = false;
        boolean minimizeToTray = false;
        boolean simpleIcons = false;
        List<String> tags = new ArrayList<>();

        try (BufferedReader reader = Files.newBufferedReader(AppPaths.legacyConfigFile(), StandardCharsets.UTF_8)) {
            String dark = reader.readLine();
            String tagLine = reader.readLine();
            String tray = reader.readLine();
            String icons = reader.readLine();
            darkMode = Boolean.parseBoolean(trim(dark));
            minimizeToTray = Boolean.parseBoolean(trim(tray));
            simpleIcons = Boolean.parseBoolean(trim(icons));
            if (tagLine != null && !tagLine.isBlank()) {
                for (String tag : tagLine.split(",", -1)) {
                    if (!tag.isBlank()) {
                        tags.add(tag.trim());
                    }
                }
            }
        } catch (IOException e) {
            warnings.add("No se pudo leer la configuración anterior: " + e.getMessage());
        }

        return new SettingsRecord(
                SettingsRecord.CURRENT_SCHEMA,
                darkMode,
                minimizeToTray,
                simpleIcons,
                tags,
                SettingsRecord.WindowState.defaults());
    }

    private List<ScriptRecord> readLegacyScripts() {
        List<ScriptRecord> scripts = new ArrayList<>();
        if (!Files.exists(AppPaths.legacyScriptsFile())) {
            return scripts;
        }

        try (BufferedReader reader = Files.newBufferedReader(AppPaths.legacyScriptsFile(), StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                String[] parts = line.split("\\|", -1);
                if (parts.length < 5) {
                    warnings.add("Se omitió una línea de scripts.dat con formato inválido.");
                    continue;
                }
                String command = migrateScriptFile(parts[2]);
                List<String> tags = new ArrayList<>();
                if (parts.length >= 6 && !parts[5].isBlank()) {
                    for (String tag : parts[5].split(",")) {
                        if (!tag.isBlank()) {
                            tags.add(tag.trim());
                        }
                    }
                }
                String icon = parts.length >= 7 ? parts[6].trim() : "";
                scripts.add(new ScriptRecord(
                        UUID.randomUUID().toString(),
                        parts[0],
                        parts[1],
                        command,
                        Boolean.parseBoolean(parts[3].trim()),
                        Boolean.parseBoolean(parts[4].trim()),
                        true,
                        tags,
                        icon,
                        hash(command)));
            }
        } catch (IOException e) {
            warnings.add("No se pudo leer scripts.dat: " + e.getMessage());
        }

        return scripts;
    }

    private String migrateScriptFile(String legacyCommand) {
        if (legacyCommand == null || legacyCommand.isBlank()) {
            return "";
        }
        try {
            Path legacyPath = Path.of(legacyCommand).toAbsolutePath().normalize();
            Path legacyRoot = AppPaths.legacyScriptsDir().toAbsolutePath().normalize();
            if (!legacyPath.startsWith(legacyRoot)) {
                return legacyCommand;
            }
            if (!Files.exists(legacyPath, LinkOption.NOFOLLOW_LINKS)) {
                warnings.add("Se omitió un script legacy inexistente: " + legacyCommand);
                return "";
            }
            if (Files.isSymbolicLink(legacyPath)
                    || !Files.isRegularFile(legacyPath, LinkOption.NOFOLLOW_LINKS)) {
                warnings.add("Se omitió un script legacy no regular: " + legacyCommand);
                return "";
            }
            PathGuard.requireInside(legacyRoot, legacyPath);
            Path fileName = legacyPath.getFileName();
            if (fileName == null) {
                warnings.add("Se omitió un script legacy sin nombre: " + legacyCommand);
                return "";
            }
            Files.createDirectories(AppPaths.scriptsDir());
            Path destination = PathGuard.uniqueDestination(AppPaths.scriptsDir(), fileName.toString());
            Files.copy(legacyPath, destination, StandardCopyOption.COPY_ATTRIBUTES);
            makeExecutable(destination);
            return destination.toString();
        } catch (SecurityException e) {
            warnings.add("Se omitió un script legacy fuera del directorio permitido: " + legacyCommand
                    + ": " + e.getMessage());
            return "";
        } catch (RuntimeException | IOException e) {
            warnings.add("No se pudo migrar el archivo del script " + legacyCommand + ": " + e.getMessage());
            return legacyCommand;
        }
    }

    private String hash(String command) {
        try {
            Path path = Path.of(command);
            return Files.isRegularFile(path) ? ContentHasher.sha256(path) : "";
        } catch (RuntimeException | IOException e) {
            return "";
        }
    }

    private void makeExecutable(Path path) {
        try {
            Files.setPosixFilePermissions(path, EnumSet.of(
                    PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE,
                    PosixFilePermission.OWNER_EXECUTE));
        } catch (UnsupportedOperationException | IOException ignored) {
            // The interpreter is invoked explicitly, so the executable bit is not required.
        }
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
