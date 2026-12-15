package com.openscriptmanager.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PathGuardTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void acceptsRegularFileInsideRoot() throws IOException {
        Path root = Files.createDirectory(temporaryDirectory.resolve("scripts"));
        Path file = Files.writeString(root.resolve("hello.sh"), "echo hi");

        assertThat(PathGuard.requireInside(root, file)).isEqualTo(file.toAbsolutePath().normalize());
    }

    @Test
    void rejectsFileOutsideRoot() throws IOException {
        Path root = Files.createDirectory(temporaryDirectory.resolve("scripts"));
        Path outside = Files.writeString(temporaryDirectory.resolve("outside.sh"), "echo hi");

        assertThatThrownBy(() -> PathGuard.requireInside(root, outside))
                .isInstanceOf(SecurityException.class);
    }

    @Test
    void rejectsSymbolicLink() throws IOException {
        Path root = Files.createDirectory(temporaryDirectory.resolve("scripts"));
        Path outside = Files.writeString(temporaryDirectory.resolve("outside.sh"), "echo hi");
        Path link = Files.createSymbolicLink(root.resolve("link.sh"), outside);

        assertThatThrownBy(() -> PathGuard.requireInside(root, link))
                .isInstanceOf(SecurityException.class);
    }

    @Test
    void rejectsFileReachedThroughASymlinkedDirectory() throws IOException {
        Path root = Files.createDirectory(temporaryDirectory.resolve("scripts"));
        Path outside = Files.createDirectory(temporaryDirectory.resolve("outside"));
        Path target = Files.writeString(outside.resolve("secret.sh"), "nope");
        Path link = Files.createSymbolicLink(root.resolve("linked"), outside);

        assertThatThrownBy(() -> PathGuard.requireInside(root, link.resolve(target.getFileName())))
                .isInstanceOf(SecurityException.class);
    }

    @Test
    void deletesOnlyRegularFilesInsideRoot() throws IOException {
        Path root = Files.createDirectory(temporaryDirectory.resolve("scripts"));
        Path file = Files.writeString(root.resolve("hello.sh"), "echo hi");

        PathGuard.deleteFileInside(root, file);

        assertThat(Files.exists(file)).isFalse();
    }

    @Test
    void refusesToDeleteDirectories() throws IOException {
        Path root = Files.createDirectory(temporaryDirectory.resolve("scripts"));
        Path directory = Files.createDirectory(root.resolve("nested"));

        assertThatThrownBy(() -> PathGuard.deleteFileInside(root, directory))
                .isInstanceOf(IOException.class);
    }

    @Test
    void createsUniqueDestinationsWithoutOverwriting() throws IOException {
        Path root = Files.createDirectory(temporaryDirectory.resolve("scripts"));
        Files.writeString(root.resolve("deploy.sh"), "one");

        Path unique = PathGuard.uniqueDestination(root, "deploy.sh");

        assertThat(unique.getFileName().toString()).isEqualTo("deploy-1.sh");
    }
}
