package com.openscriptmanager.platform;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TerminalCommandBuilderTest {

    private final Path log = Path.of("/tmp/logs/script.log");

    @Test
    void dashDashTerminalsReceiveCommandAsSeparateArguments() {
        for (String terminal : List.of("ptyxis", "kgx", "gnome-terminal", "xdg-terminal-exec", "blackbox-terminal")) {
            assertThat(TerminalCommandBuilder.build(terminal, log))
                    .as(terminal)
                    .containsExactly(terminal, "--", "tail", "-n", "+1", "-F", log.toString());
        }
    }

    @Test
    void executeXTerminalsUseMinusX() {
        for (String terminal : List.of("xfce4-terminal", "mate-terminal", "terminator")) {
            assertThat(TerminalCommandBuilder.build(terminal, log))
                    .as(terminal)
                    .containsExactly(terminal, "-x", "tail", "-n", "+1", "-F", log.toString());
        }
    }

    @Test
    void executeTerminalsUseMinusE() {
        for (String terminal : List.of("konsole", "xterm", "urxvt", "rxvt", "st", "alacritty",
                "ghostty", "contour", "qterminal", "lxterminal", "x-terminal-emulator")) {
            assertThat(TerminalCommandBuilder.build(terminal, log))
                    .as(terminal)
                    .containsExactly(terminal, "-e", "tail", "-n", "+1", "-F", log.toString());
        }
    }

    @Test
    void directTerminalsReceiveCommandWithoutOption() {
        for (String terminal : List.of("foot", "kitty")) {
            assertThat(TerminalCommandBuilder.build(terminal, log))
                    .as(terminal)
                    .containsExactly(terminal, "tail", "-n", "+1", "-F", log.toString());
        }
    }

    @Test
    void weztermUsesStartSubcommand() {
        assertThat(TerminalCommandBuilder.build("wezterm", log))
                .containsExactly("wezterm", "start", "--", "tail", "-n", "+1", "-F", log.toString());
    }

    @Test
    void stringCommandTerminalsQuoteTheLogPath() {
        Path tricky = Path.of("/tmp/my logs/script'1.log");
        String expected = "tail -n +1 -F '/tmp/my logs/script'\\''1.log'";

        assertThat(TerminalCommandBuilder.build("tilix", tricky))
                .containsExactly("tilix", "-e", expected);
        assertThat(TerminalCommandBuilder.build("sakura", tricky))
                .containsExactly("sakura", "-x", expected);
        assertThat(TerminalCommandBuilder.build("deepin-terminal", tricky))
                .containsExactly("deepin-terminal", "-e", expected);
    }

    @Test
    void recognisesTerminalByFullPath() {
        assertThat(TerminalCommandBuilder.build("/usr/bin/ptyxis", log))
                .containsExactly("/usr/bin/ptyxis", "--", "tail", "-n", "+1", "-F", log.toString());
    }

    @Test
    void unknownTerminalFallsBackToExecuteOption() {
        assertThat(TerminalCommandBuilder.build("mystery-terminal", log))
                .containsExactly("mystery-terminal", "-e", "tail", "-n", "+1", "-F", log.toString());
    }
}
