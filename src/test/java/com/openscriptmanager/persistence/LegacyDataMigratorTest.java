package com.openscriptmanager.persistence;

import com.openscriptmanager.config.AppPaths;
import com.openscriptmanager.config.SettingsRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class LegacyDataMigratorTest {

    @TempDir
    Path temporaryDirectory;

    private Path legacyDirectory;

    @BeforeEach
    void configureIndependentDirectories() {
        System.setProperty("osm.config.dir", temporaryDirectory.resolve("config").toString());
        System.setProperty("osm.data.dir", temporaryDirectory.resolve("data").toString());
        System.setProperty("osm.cache.dir", temporaryDirectory.resolve("cache").toString());
        System.setProperty("osm.state.dir", temporaryDirectory.resolve("state").toString());
        legacyDirectory = temporaryDirectory.resolve("legacy");
        System.setProperty("osm.legacy.dir", legacyDirectory.toString());
    }

    @AfterEach
    void clearOverrides() {
        System.clearProperty("osm.config.dir");
        System.clearProperty("osm.data.dir");
        System.clearProperty("osm.cache.dir");
        System.clearProperty("osm.state.dir");
        System.clearProperty("osm.legacy.dir");
    }

    @Test
    void migratesSettingsAndScriptsWithoutDeletingLegacyData() throws IOException {
        Files.createDirectories(legacyDirectory.resolve("scripts"));
        Files.writeString(legacyDirectory.resolve("config.dat"), "true\nweb,ops\nfalse\ntrue\n");
        Files.writeString(legacyDirectory.resolve("scripts").resolve("deploy.sh"), "#!/bin/bash\necho hi\n");
        String legacyCommand = legacyDirectory.resolve("scripts").resolve("deploy.sh").toString();
        Files.writeString(legacyDirectory.resolve("scripts.dat"),
                "Deploy|Deploys|" + legacyCommand + "|true|false|ops|gnubash\n");

        LegacyDataMigrator migrator = new LegacyDataMigrator();
        Optional<SettingsRecord> settings = migrator.settingsIfNeeded();
        Optional<List<ScriptRecord>> scripts = migrator.scriptsIfNeeded();

        assertThat(settings).isPresent();
        assertThat(settings.get().darkMode()).isTrue();
        assertThat(settings.get().globalTags()).containsExactly("web", "ops");
        assertThat(scripts).isPresent();
        assertThat(scripts.get()).hasSize(1);
        ScriptRecord script = scripts.get().get(0);
        assertThat(script.name()).isEqualTo("Deploy");
        assertThat(script.favorite()).isTrue();
        assertThat(Path.of(script.command())).exists();
        assertThat(Path.of(script.command()).getParent()).isEqualTo(AppPaths.scriptsDir());
        assertThat(Files.exists(legacyDirectory.resolve("scripts.dat"))).isTrue();
    }

    @Test
    void staysInactiveWhenNewDataExists() throws IOException {
        Files.createDirectories(AppPaths.configDir());
        Files.writeString(AppPaths.settingsFile(), "{}");
        LegacyDataMigrator migrator = new LegacyDataMigrator();

        assertThat(migrator.settingsIfNeeded()).isEmpty();
        assertThat(migrator.scriptsIfNeeded()).isEmpty();
    }

    @Test
    @EnabledOnOs(OS.LINUX)
    void skipsLegacySymlinkToAFileOutsideTheLegacyDirectory() throws IOException {
        Files.createDirectories(legacyDirectory.resolve("scripts"));
        Path outside = Files.writeString(temporaryDirectory.resolve("outside.sh"), "echo outside");
        Path link = Files.createSymbolicLink(legacyDirectory.resolve("scripts").resolve("linked.sh"), outside);
        Files.writeString(legacyDirectory.resolve("scripts.dat"),
                "Linked||" + link + "|false|false||\n");

        Optional<List<ScriptRecord>> scripts = new LegacyDataMigrator().scriptsIfNeeded();

        assertThat(scripts).isPresent();
        assertThat(scripts.get()).singleElement()
                .satisfies(record -> assertThat(record.command()).isEmpty());
        assertThat(Files.exists(AppPaths.scriptsDir().resolve("linked.sh"))).isFalse();
    }
}
