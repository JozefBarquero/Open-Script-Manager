package com.openscriptmanager.utils;

import com.openscriptmanager.config.AppPaths;
import com.openscriptmanager.persistence.ScriptRecord;
import com.openscriptmanager.persistence.ScriptRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BackupServiceTest {

    @TempDir
    Path temporaryDirectory;

    @BeforeEach
    void configureDirectories() throws Exception {
        System.setProperty("osm.data.dir", temporaryDirectory.resolve("data").toString());
        System.setProperty("osm.config.dir", temporaryDirectory.resolve("config").toString());
        System.setProperty("osm.cache.dir", temporaryDirectory.resolve("cache").toString());
        Files.createDirectories(AppPaths.scriptsDir());
        Path script = Files.writeString(AppPaths.scriptsDir().resolve("task.sh"), "echo backup");
        ScriptRecord record = new ScriptRecord("id-backup", "Backup", "", script.toString(), false, false,
                true, List.of(), "", "");
        new ScriptRepository(AppPaths.scriptsFile()).save(List.of(record));
    }

    @AfterEach
    void clearDirectories() {
        System.clearProperty("osm.data.dir");
        System.clearProperty("osm.config.dir");
        System.clearProperty("osm.cache.dir");
    }

    @Test
    void exportsAndReimportsScripts() throws Exception {
        Path archive = temporaryDirectory.resolve("backup.zip");

        BackupService.exportTo(archive);
        assertThat(Files.isRegularFile(archive)).isTrue();

        BackupService.ImportResult result = BackupService.readForImport(archive);

        assertThat(result.records()).hasSize(1);
        assertThat(result.records().get(0).name()).isEqualTo("Backup");
        assertThat(Files.isRegularFile(Path.of(result.records().get(0).command()))).isTrue();
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void exportedArchiveIsOwnerOnlyOnPosix() throws Exception {
        Path archive = temporaryDirectory.resolve("private-backup.zip");

        BackupService.exportTo(archive);

        if (Files.getFileStore(archive).supportsFileAttributeView("posix")) {
            assertThat(Files.getPosixFilePermissions(archive)).containsExactlyInAnyOrder(
                    PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE);
        }
    }

    @Test
    void rejectsScriptsStoredOutsideTheArchive() throws Exception {
        Path secret = Files.writeString(temporaryDirectory.resolve("outside-secret.sh"), "echo secret");
        Path scriptsJson = temporaryDirectory.resolve("outside-scripts.json");
        new ScriptRepository(scriptsJson).save(List.of(new ScriptRecord("evil", "Evil", "",
                secret.toString(), false, true, true, List.of(), "", "")));
        Path archive = writeArchive("outside.zip", Map.of("scripts.json", scriptsJson));

        BackupService.ImportResult result = BackupService.readForImport(archive);

        assertThat(result.records()).isEmpty();
        assertThat(result.warnings()).anyMatch(warning -> warning.contains("no incluido"));
        try (var files = Files.list(AppPaths.scriptsDir())) {
            assertThat(files.map(path -> path.getFileName().toString()).toList())
                    .containsExactly("task.sh");
        }
    }

    @Test
    void importDisablesAutomaticExecutionAndAssignsANewId() throws Exception {
        Path staged = Files.writeString(temporaryDirectory.resolve("staged.sh"), "echo imported");
        Path scriptsJson = temporaryDirectory.resolve("staged-scripts.json");
        new ScriptRepository(scriptsJson).save(List.of(new ScriptRecord(
                "evil-id", "Staged", "", "staged.sh", false, true, true, List.of("tag"), "", "",
                30, "/tmp", List.of("--flag"), 5, Map.of("KEY", "value"), true)));
        Path archive = writeArchive("staged.zip", Map.of(
                "scripts.json", scriptsJson,
                "scripts/staged.sh", staged));

        BackupService.ImportResult result = BackupService.readForImport(archive);

        assertThat(result.records()).hasSize(1);
        ScriptRecord imported = result.records().get(0);
        assertThat(imported.id()).isNotEqualTo("evil-id");
        assertThat(imported.autoStart()).isFalse();
        assertThat(imported.scheduleMinutes()).isZero();
        assertThat(imported.restartOnFailure()).isFalse();
        assertThat(imported.enabled()).isTrue();
        assertThat(Path.of(imported.command()).getParent()).isEqualTo(AppPaths.scriptsDir());
        assertThat(Files.readString(Path.of(imported.command()))).isEqualTo("echo imported");
        assertThat(imported.contentHash()).isEmpty();
    }

    @Test
    void rejectsArchivesWithTooManyEntries() throws Exception {
        Path archive = temporaryDirectory.resolve("many.zip");
        try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(archive))) {
            for (int index = 0; index < 2_001; index++) {
                output.putNextEntry(new ZipEntry("entry-" + index + ".txt"));
                output.write('x');
                output.closeEntry();
            }
        }

        assertThatThrownBy(() -> BackupService.readForImport(archive))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("demasiadas entradas");
    }

    @Test
    void rejectsEntriesExceedingTheSizeLimit() throws Exception {
        Path archive = temporaryDirectory.resolve("large.zip");
        byte[] zeros = new byte[8192];
        try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(archive))) {
            output.putNextEntry(new ZipEntry("scripts/big.sh"));
            long remaining = 33L * 1024 * 1024;
            while (remaining > 0) {
                int length = (int) Math.min(zeros.length, remaining);
                output.write(zeros, 0, length);
                remaining -= length;
            }
            output.closeEntry();
        }

        assertThatThrownBy(() -> BackupService.readForImport(archive))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("tamaño máximo");
    }

    private Path writeArchive(String name, Map<String, Path> entries) throws IOException {
        Path archive = temporaryDirectory.resolve(name);
        try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(archive))) {
            for (Map.Entry<String, Path> entry : entries.entrySet()) {
                output.putNextEntry(new ZipEntry(entry.getKey()));
                Files.copy(entry.getValue(), output);
                output.closeEntry();
            }
        }
        return archive;
    }
}
