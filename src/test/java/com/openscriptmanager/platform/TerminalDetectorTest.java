package com.openscriptmanager.platform;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

import static org.assertj.core.api.Assertions.assertThat;

class TerminalDetectorTest {

    @TempDir
    Path temporaryDirectory;

    private Path createExecutable(Path directory, String name) throws IOException {
        Files.createDirectories(directory);
        Path file = directory.resolve(name);
        Files.writeString(file, "#!/bin/sh\nexit 0\n");
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rwxr-xr-x"));
        return file;
    }

    @Test
    void detectsPtyxisWhenItIsTheOnlyInstalledTerminal() throws IOException {
        Path bin = temporaryDirectory.resolve("bin");
        createExecutable(bin, "ptyxis");

        assertThat(TerminalDetector.detect(bin.toString(), null, null)).contains("ptyxis");
    }

    @Test
    void respectsTerminalEnvironmentVariable() throws IOException {
        Path bin = temporaryDirectory.resolve("bin");
        createExecutable(bin, "ptyxis");
        createExecutable(bin, "kitty");

        assertThat(TerminalDetector.detect(bin.toString(), "kitty", "GNOME")).contains("kitty");
    }

    @Test
    void acceptsAbsoluteTerminalPathEvenWithoutPath() throws IOException {
        Path bin = temporaryDirectory.resolve("custom");
        Path ptyxis = createExecutable(bin, "ptyxis");

        assertThat(TerminalDetector.detect("", ptyxis.toString(), null)).contains(ptyxis.toString());
    }

    @Test
    void prefersXdgTerminalExecWhenInstalled() throws IOException {
        Path bin = temporaryDirectory.resolve("bin");
        createExecutable(bin, "ptyxis");
        createExecutable(bin, "xdg-terminal-exec");

        assertThat(TerminalDetector.detect(bin.toString(), null, null)).contains("xdg-terminal-exec");
    }

    @Test
    void prefersTerminalMatchingDesktopEnvironment() throws IOException {
        Path bin = temporaryDirectory.resolve("bin");
        createExecutable(bin, "ptyxis");
        createExecutable(bin, "konsole");
        createExecutable(bin, "xfce4-terminal");

        assertThat(TerminalDetector.detect(bin.toString(), null, "KDE")).contains("konsole");
        assertThat(TerminalDetector.detect(bin.toString(), null, "XFCE")).contains("xfce4-terminal");
        assertThat(TerminalDetector.detect(bin.toString(), null, "GNOME")).contains("ptyxis");
    }

    @Test
    void checksPreferenceOrderAcrossAllPathDirectories() throws IOException {
        Path first = temporaryDirectory.resolve("first");
        Path second = temporaryDirectory.resolve("second");
        createExecutable(first, "xterm");
        createExecutable(second, "ptyxis");
        String path = first + File.pathSeparator + second;

        assertThat(TerminalDetector.detect(path, null, null)).contains("ptyxis");
    }

    @Test
    void ignoresNonExecutableFiles() throws IOException {
        Path bin = temporaryDirectory.resolve("bin");
        Files.createDirectories(bin);
        Path ptyxis = bin.resolve("ptyxis");
        Files.writeString(ptyxis, "#!/bin/sh\n");
        Files.setPosixFilePermissions(ptyxis, PosixFilePermissions.fromString("rw-r--r--"));
        createExecutable(bin, "xterm");

        assertThat(TerminalDetector.detect(bin.toString(), null, null)).contains("xterm");
    }

    @Test
    void returnsEmptyWhenNothingIsAvailable() {
        assertThat(TerminalDetector.detect("", null, null)).isEmpty();
        assertThat(TerminalDetector.detect(temporaryDirectory.toString(), null, null)).isEmpty();
    }
}
