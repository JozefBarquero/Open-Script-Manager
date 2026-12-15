package com.openscriptmanager.platform;

import com.openscriptmanager.config.AppLog;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Translates "open this log file in a terminal" into each emulator's command line syntax.
 */
public final class TerminalCommandBuilder {

    private static final Logger LOG = AppLog.get(TerminalCommandBuilder.class);
    private static final List<String> TAIL_COMMAND = List.of("tail", "-n", "+1", "-F");

    private enum Style {
        DASH_DASH,
        EXECUTE,
        EXECUTE_X,
        DIRECT,
        WEZTERM,
        COMMAND_STRING
    }

    private record Profile(Style style, String option) {
        static Profile of(Style style) {
            return new Profile(style, "");
        }

        static Profile stringCommand(String option) {
            return new Profile(Style.COMMAND_STRING, option);
        }
    }

    private static final Map<String, Profile> PROFILES = Map.ofEntries(
            Map.entry("ptyxis", Profile.of(Style.DASH_DASH)),
            Map.entry("kgx", Profile.of(Style.DASH_DASH)),
            Map.entry("gnome-terminal", Profile.of(Style.DASH_DASH)),
            Map.entry("xdg-terminal-exec", Profile.of(Style.DASH_DASH)),
            Map.entry("blackbox-terminal", Profile.of(Style.DASH_DASH)),
            Map.entry("xfce4-terminal", Profile.of(Style.EXECUTE_X)),
            Map.entry("mate-terminal", Profile.of(Style.EXECUTE_X)),
            Map.entry("terminator", Profile.of(Style.EXECUTE_X)),
            Map.entry("konsole", Profile.of(Style.EXECUTE)),
            Map.entry("xterm", Profile.of(Style.EXECUTE)),
            Map.entry("urxvt", Profile.of(Style.EXECUTE)),
            Map.entry("rxvt", Profile.of(Style.EXECUTE)),
            Map.entry("st", Profile.of(Style.EXECUTE)),
            Map.entry("alacritty", Profile.of(Style.EXECUTE)),
            Map.entry("ghostty", Profile.of(Style.EXECUTE)),
            Map.entry("contour", Profile.of(Style.EXECUTE)),
            Map.entry("qterminal", Profile.of(Style.EXECUTE)),
            Map.entry("lxterminal", Profile.of(Style.EXECUTE)),
            Map.entry("x-terminal-emulator", Profile.of(Style.EXECUTE)),
            Map.entry("foot", Profile.of(Style.DIRECT)),
            Map.entry("kitty", Profile.of(Style.DIRECT)),
            Map.entry("wezterm", Profile.of(Style.WEZTERM)),
            Map.entry("tilix", Profile.stringCommand("-e")),
            Map.entry("sakura", Profile.stringCommand("-x")),
            Map.entry("deepin-terminal", Profile.stringCommand("-e")));

    private TerminalCommandBuilder() {
    }

    public static List<String> build(String terminal, Path logFile) {
        String executable = terminal == null ? "" : terminal;
        Profile profile = PROFILES.get(executableName(executable));
        if (profile == null) {
            LOG.log(Level.WARNING, "Terminal no reconocida: {0}", executable);
            profile = Profile.of(Style.EXECUTE);
        }

        String path = logFile.toString();
        List<String> tail = new ArrayList<>(TAIL_COMMAND);
        tail.add(path);

        List<String> command = new ArrayList<>();
        command.add(executable);
        switch (profile.style()) {
            case DASH_DASH -> {
                command.add("--");
                command.addAll(tail);
            }
            case EXECUTE_X -> {
                command.add("-x");
                command.addAll(tail);
            }
            case EXECUTE -> {
                command.add("-e");
                command.addAll(tail);
            }
            case DIRECT -> command.addAll(tail);
            case WEZTERM -> {
                command.add("start");
                command.add("--");
                command.addAll(tail);
            }
            case COMMAND_STRING -> {
                command.add(profile.option());
                command.add(commandString(path));
            }
        }
        return command;
    }

    private static String executableName(String terminal) {
        Path fileName = Path.of(terminal).getFileName();
        return fileName == null ? terminal : fileName.toString();
    }

    private static String commandString(String path) {
        return "tail -n +1 -F " + quote(path);
    }

    private static String quote(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }
}
