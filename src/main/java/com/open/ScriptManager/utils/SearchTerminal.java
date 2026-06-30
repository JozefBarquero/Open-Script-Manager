package com.open.ScriptManager.utils;

import java.io.IOException;

public class SearchTerminal {
    public String searchName() {
        String[][] terminalCommand = {
                {"gnome-terminal"},
                {"konsole"},
                {"xfce4-terminal"},
                {"lxterminal"},
                {"xterm"}
        };

        boolean success = false;

        for (String[] comando : terminalCommand) {
            try {
                Process terminal = new ProcessBuilder(comando).start();
                terminal.destroy();
                success = true;
                return comando[0];
            } catch (IOException e) {
                //System.out.println("Fallo con: "  + comando[0]);
            }
        }

        if (!success) {
            System.out.println("No se encontró ninguna terminal compatible instalada.");
        }
        return "";
    }
}
