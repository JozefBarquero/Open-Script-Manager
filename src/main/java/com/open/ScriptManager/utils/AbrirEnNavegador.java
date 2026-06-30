package com.open.ScriptManager.utils;

import java.awt.*;
import java.net.URI;

public class AbrirEnNavegador {
    public static void openURL(String url) {
        new Thread(() -> {
            try {
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                    Desktop.getDesktop().browse(new URI(url));
                } else {
                    Runtime.getRuntime().exec("xdg-open " + url);
                }
            } catch (Exception e) {
                e.printStackTrace();
                System.err.println("No se pudo abrir el enlace: " + url);
            }
        }).start();
    }
}
