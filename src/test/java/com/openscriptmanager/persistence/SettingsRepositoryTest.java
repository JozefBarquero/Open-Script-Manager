package com.openscriptmanager.persistence;

import com.openscriptmanager.config.SettingsRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SettingsRepositoryTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void returnsDefaultsWhenFileDoesNotExist() {
        SettingsRepository repository = new SettingsRepository(temporaryDirectory.resolve("settings.json"));

        SettingsRecord settings = repository.load();

        assertThat(settings.darkMode()).isFalse();
        assertThat(settings.window().width()).isEqualTo(1100);
    }

    @Test
    void persistsAndReloadsSettings() throws IOException {
        Path file = temporaryDirectory.resolve("settings.json");
        SettingsRepository repository = new SettingsRepository(file);
        SettingsRecord original = new SettingsRecord(1, true, false, true, List.of("web", "ops"),
                new SettingsRecord.WindowState(10, 20, 1280, 720, true));

        repository.save(original);

        assertThat(Files.exists(file)).isTrue();
        SettingsRecord reloaded = repository.load();
        assertThat(reloaded).isEqualTo(original);
    }

    @Test
    void quarantinesCorruptedFiles() throws IOException {
        Path file = Files.writeString(temporaryDirectory.resolve("settings.json"), "{not json");
        SettingsRepository repository = new SettingsRepository(file);

        assertThatThrownBy(repository::load).isInstanceOf(DataStoreException.class);
        assertThat(Files.exists(file)).isFalse();
        try (var files = Files.list(temporaryDirectory)) {
            assertThat(files.anyMatch(path -> path.getFileName().toString().contains(".corrupt-"))).isTrue();
        }
    }
}
