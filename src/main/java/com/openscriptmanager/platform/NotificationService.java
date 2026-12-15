package com.openscriptmanager.platform;

import com.openscriptmanager.config.AppLog;

import java.io.IOException;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class NotificationService {

    private static final Logger LOG = AppLog.get(NotificationService.class);

    private NotificationService() {
    }

    public static void notify(String title, String message) {
        try {
            new ProcessBuilder(List.of("notify-send", "--app-name=Open Script Manager", title, message)).start();
        } catch (IOException e) {
            LOG.log(Level.FINE, "No se pudo mostrar la notificación", e);
        }
    }
}
