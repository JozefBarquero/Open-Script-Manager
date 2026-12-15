package com.openscriptmanager.utils;

import com.openscriptmanager.config.AppLog;
import com.openscriptmanager.config.AppPaths;
import com.openscriptmanager.persistence.ScriptRecord;
import com.openscriptmanager.persistence.ScriptRepository;
import com.openscriptmanager.security.PathGuard;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public final class BackupService {

    private static final Logger LOG = AppLog.get(BackupService.class);
    private static final int MAX_ENTRIES = 2_000;
    private static final long MAX_ENTRY_BYTES = 32L * 1024 * 1024;
    private static final long MAX_TOTAL_BYTES = 128L * 1024 * 1024;

    private BackupService() {
    }

    public static void exportTo(Path destination) throws IOException {
        Path target = destination.toAbsolutePath().normalize();
        Path parent = target.getParent();
        if (parent == null) {
            throw new IOException("El destino del backup no tiene directorio padre: " + destination);
        }
        Files.createDirectories(parent);

        Path temporary = Files.createTempFile(parent, ".osm-backup-", ".tmp");
        try {
            try {
                Files.setPosixFilePermissions(temporary, EnumSet.of(
                        PosixFilePermission.OWNER_READ,
                        PosixFilePermission.OWNER_WRITE));
            } catch (UnsupportedOperationException ignored) {
                // Non-POSIX platforms rely on their native ACLs.
            }

            try (ZipOutputStream output = new ZipOutputStream(
                    Files.newOutputStream(temporary, StandardOpenOption.TRUNCATE_EXISTING))) {
                addFile(output, "settings.json", AppPaths.settingsFile());
                addFile(output, "scripts.json", AppPaths.scriptsFile());
                Path scriptsDir = AppPaths.scriptsDir();
                if (Files.isDirectory(scriptsDir)) {
                    try (Stream<Path> files = Files.list(scriptsDir)) {
                        for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                            addFile(output, "scripts/" + file.getFileName(), file);
                        }
                    }
                }
            }

            try {
                Files.move(temporary, target,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public record ImportResult(List<ScriptRecord> records, List<String> warnings) {
    }

    public static ImportResult readForImport(Path archive) throws IOException {
        Files.createDirectories(AppPaths.cacheDir());
        Path temporary = Files.createTempDirectory(AppPaths.cacheDir(), "import-")
                .toAbsolutePath().normalize();
        try {
            extract(archive, temporary);
            Path scriptsJson = temporary.resolve("scripts.json");
            if (!Files.isRegularFile(scriptsJson, LinkOption.NOFOLLOW_LINKS)) {
                return new ImportResult(List.of(), List.of("El archivo no contiene scripts.json."));
            }
            List<ScriptRecord> source = new ScriptRepository(scriptsJson).load();
            Path stagedRoot = temporary.resolve("scripts").normalize();
            List<ScriptRecord> imported = new ArrayList<>();
            List<String> warnings = new ArrayList<>();
            for (ScriptRecord record : source) {
                if (record.name() == null || record.name().isBlank()
                        || record.command() == null || record.command().isBlank()) {
                    warnings.add("Saltado un script sin nombre o archivo.");
                    continue;
                }
                String fileName;
                try {
                    Path name = Path.of(record.command()).getFileName();
                    fileName = name == null ? "" : name.toString();
                } catch (RuntimeException e) {
                    warnings.add("Saltado un script con ruta inválida: " + record.name());
                    continue;
                }
                String safeName = PathGuard.sanitizeFileName(fileName);
                Path staged = stagedRoot.resolve(safeName).normalize();
                if (!staged.startsWith(stagedRoot)
                        || Files.isSymbolicLink(staged)
                        || !Files.isRegularFile(staged, LinkOption.NOFOLLOW_LINKS)) {
                    warnings.add("Saltado (archivo no incluido en el backup): " + record.name());
                    continue;
                }
                Path destination = PathGuard.uniqueDestination(AppPaths.scriptsDir(), safeName);
                Files.copy(staged, destination, StandardCopyOption.COPY_ATTRIBUTES);
                makeExecutable(destination);
                imported.add(new ScriptRecord(
                        UUID.randomUUID().toString(),
                        record.name(),
                        record.description(),
                        destination.toString(),
                        record.favorite(),
                        false,
                        record.enabled(),
                        record.tags(),
                        record.icon(),
                        "",
                        record.timeoutSeconds(),
                        record.workingDirectory(),
                        record.arguments(),
                        0,
                        record.environment(),
                        false));
            }
            return new ImportResult(imported, warnings);
        } finally {
            deleteRecursively(temporary);
        }
    }

    private static void extract(Path archive, Path destination) throws IOException {
        Path root = destination.toAbsolutePath().normalize();
        int entryCount = 0;
        long totalBytes = 0;
        byte[] buffer = new byte[8192];
        try (ZipInputStream input = new ZipInputStream(Files.newInputStream(archive))) {
            ZipEntry entry;
            while ((entry = input.getNextEntry()) != null) {
                if (++entryCount > MAX_ENTRIES) {
                    throw new IOException("El backup contiene demasiadas entradas.");
                }
                Path target;
                try {
                    target = root.resolve(entry.getName()).normalize();
                } catch (RuntimeException e) {
                    throw new IOException("El backup contiene una ruta inválida: " + entry.getName(), e);
                }
                if (!target.startsWith(root)) {
                    throw new IOException("El backup contiene una ruta inválida: " + entry.getName());
                }
                if (entry.isDirectory()) {
                    Files.createDirectories(target);
                    continue;
                }
                Files.createDirectories(target.getParent());
                long entryBytes = 0;
                try (var output = Files.newOutputStream(target,
                        StandardOpenOption.CREATE,
                        StandardOpenOption.TRUNCATE_EXISTING,
                        StandardOpenOption.WRITE)) {
                    int read;
                    while ((read = input.read(buffer)) != -1) {
                        entryBytes += read;
                        totalBytes += read;
                        if (entryBytes > MAX_ENTRY_BYTES || totalBytes > MAX_TOTAL_BYTES) {
                            throw new IOException("El backup excede el tamaño máximo permitido.");
                        }
                        output.write(buffer, 0, read);
                    }
                }
            }
        }
    }

    private static void addFile(ZipOutputStream output, String entryName, Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            return;
        }
        output.putNextEntry(new ZipEntry(entryName));
        Files.copy(file, output);
        output.closeEntry();
    }

    private static void deleteRecursively(Path directory) {
        try (Stream<Path> paths = Files.walk(directory)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException e) {
                    LOG.log(Level.FINE, "No se pudo borrar " + path, e);
                }
            });
        } catch (IOException e) {
            LOG.log(Level.WARNING, "No se pudo limpiar el directorio temporal de importación", e);
        }
    }

    private static void makeExecutable(Path path) {
        try {
            Files.setPosixFilePermissions(path, EnumSet.of(
                    PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE,
                    PosixFilePermission.OWNER_EXECUTE));
        } catch (UnsupportedOperationException | IOException ignored) {
            // The interpreter is invoked explicitly, so the executable bit is not required.
        }
    }
}
