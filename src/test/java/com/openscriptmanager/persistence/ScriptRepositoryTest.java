package com.openscriptmanager.persistence;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScriptRepositoryTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void persistsAndReloadsScripts() {
        Path file = temporaryDirectory.resolve("scripts.json");
        ScriptRepository repository = new ScriptRepository(file);
        ScriptRecord record = new ScriptRecord("id-1", "Deploy", "Deploys the app", "/tmp/deploy.sh",
                true, false, true, List.of("ops"), "gnubash", "abc");

        repository.save(List.of(record));

        assertThat(repository.load()).containsExactly(record);
    }

    @Test
    void persistsTitlesAndTagsWithSeparators() {
        Path file = temporaryDirectory.resolve("scripts.json");
        ScriptRepository repository = new ScriptRepository(file);
        ScriptRecord record = new ScriptRecord("id-1", "Deploy | prod", "Line one\nLine two",
                "/tmp/deploy.sh", false, false, true, List.of("a,b", "c|d"), "", "");

        repository.save(List.of(record));

        assertThat(repository.load()).containsExactly(record);
    }

    @Test
    void createsBackupOnSubsequentSaves() throws IOException {
        Path file = temporaryDirectory.resolve("scripts.json");
        ScriptRepository repository = new ScriptRepository(file);
        repository.save(List.of(new ScriptRecord("id-1", "One", "", "/tmp/one.sh", false, false,
                true, List.of(), "", "")));
        repository.save(List.of(new ScriptRecord("id-2", "Two", "", "/tmp/two.sh", false, false,
                true, List.of(), "", "")));

        assertThat(Files.exists(temporaryDirectory.resolve("scripts.json.bak"))).isTrue();
        assertThat(repository.load()).extracting(ScriptRecord::id).containsExactly("id-2");
    }

    @Test
    void quarantinesCorruptedFiles() throws IOException {
        Path file = Files.writeString(temporaryDirectory.resolve("scripts.json"), "not json");
        ScriptRepository repository = new ScriptRepository(file);

        assertThatThrownBy(repository::load).isInstanceOf(DataStoreException.class);
        assertThat(Files.exists(file)).isFalse();
    }
}
