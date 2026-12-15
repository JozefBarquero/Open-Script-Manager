package com.openscriptmanager.platform;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Finds an installed terminal by looking at PATH. It never launches a terminal just to
 * test it, which previously opened windows during startup.
 */
public final class TerminalDetector {

    private static final String XDG_TERMINAL_EXEC = "xdg-terminal-exec";

    private static final List<String> KNOWN_TERMINALS = List.of(
            "ptyxis",
            "kgx",
            "gnome-terminal",
            "konsole",
            "xfce4-terminal",
            "mate-terminal",
            "tilix",
            "terminator",
            "kitty",
            "alacritty",
            "foot",
            "wezterm",
            "ghostty",
            "contour",
            "qterminal",
            "lxterminal",
            "sakura",
            "blackbox-terminal",
            "deepin-terminal",
            "urxvt",
            "rxvt",
            "st",
            "xterm",
            "x-terminal-emulator");

    private TerminalDetector() {
    }

    public static Optional<String> detect() {
        return detect(System.getenv("PATH"), System.getenv("TERMINAL"), System.getenv("XDG_CURRENT_DESKTOP"));
    }

    static Optional<String> detect(String pathEnv, String terminalEnv, String desktopEnv) {
        String path = pathEnv == null ? "" : pathEnv;
        String configured = terminalEnv == null ? "" : terminalEnv.trim();
        if (!configured.isEmpty() && isExecutable(configured, path)) {
            return Optional.of(configured);
        }
        if (path.isBlank()) {
            return Optional.empty();
        }
        if (findInPath(XDG_TERMINAL_EXEC, path)) {
            return Optional.of(XDG_TERMINAL_EXEC);
        }
        for (String terminal : preferredTerminals(desktopEnv)) {
            if (findInPath(terminal, path)) {
                return Optional.of(terminal);
            }
        }
        return Optional.empty();
    }

    static List<String> preferredTerminals(String desktopEnv) {
        String desktop = desktopEnv == null ? "" : desktopEnv.toUpperCase(Locale.ROOT);
        List<String> preferred = new ArrayList<>();
        if (desktop.contains("KDE")) {
            preferred.add("konsole");
        } else if (desktop.contains("XFCE")) {
            preferred.add("xfce4-terminal");
        } else if (desktop.contains("MATE")) {
            preferred.add("mate-terminal");
        } else if (desktop.contains("LXQT") || desktop.contains("LXDE")) {
            preferred.add("qterminal");
            preferred.add("lxterminal");
        } else if (desktop.contains("DEEPIN")) {
            preferred.add("deepin-terminal");
        } else if (desktop.contains("BUDGIE")) {
            preferred.add("tilix");
            preferred.add("gnome-terminal");
        } else if (desktop.contains("CINNAMON")) {
            preferred.add("gnome-terminal");
            preferred.add("ptyxis");
        } else if (desktop.contains("GNOME")) {
            preferred.add("ptyxis");
            preferred.add("kgx");
            preferred.add("gnome-terminal");
        }
        for (String terminal : KNOWN_TERMINALS) {
            if (!preferred.contains(terminal)) {
                preferred.add(terminal);
            }
        }
        return preferred;
    }

    private static boolean findInPath(String name, String pathEnv) {
        if (pathEnv == null || pathEnv.isBlank()) {
            return false;
        }
        for (String directory : pathEnv.split(File.pathSeparator)) {
            if (directory.isBlank()) {
                continue;
            }
            Path candidate = Path.of(directory, name);
            if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isExecutable(String command, String pathEnv) {
        if (command.contains(File.separator)) {
            Path path = Path.of(command);
            return Files.isRegularFile(path) && Files.isExecutable(path);
        }
        return findInPath(command, pathEnv);
    }
}
