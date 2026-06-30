package com.open.ScriptManager.utils;

import java.util.HashMap;
import java.util.Map;

public class TerminalRunner {

    private static final Map<String, String> TERMINAL_COMMANDS = new HashMap<>();

    static {
        TERMINAL_COMMANDS.put("gnome-terminal", "gnome-terminal -- bash -c \"comando\"");
        TERMINAL_COMMANDS.put("konsole", "konsole -e bash -c \"comando\"");
        TERMINAL_COMMANDS.put("xfce4-terminal", "xfce4-terminal -e 'bash -c \"comando\"'");
        TERMINAL_COMMANDS.put("lxterminal", "lxterminal -e bash -c \"comando\"");
        TERMINAL_COMMANDS.put("xterm", "xterm -e bash -c \"comando\"");
    }

    public String getTerminalCommand(String terminal, String command) {
        String template = TERMINAL_COMMANDS.get(terminal);

        if (template == null) {
            throw new IllegalArgumentException("Terminal no soportada: " + terminal);
        }

        return template.replace("comando", command);
    }
}