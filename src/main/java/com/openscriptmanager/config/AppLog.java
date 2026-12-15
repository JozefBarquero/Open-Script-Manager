package com.openscriptmanager.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.FileHandler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

public final class AppLog {

    private static final Logger ROOT = Logger.getLogger("com.openscriptmanager");
    private static volatile boolean configured;

    private AppLog() {
    }

    public static synchronized void configure(Path logDirectory) {
        if (configured) {
            return;
        }
        try {
            Files.createDirectories(logDirectory);
            FileHandler handler = new FileHandler(
                    logDirectory.resolve("app.log").toString(),
                    5_000_000,
                    3,
                    true);
            handler.setEncoding("UTF-8");
            handler.setFormatter(new SimpleFormatter());
            ROOT.addHandler(handler);
            ROOT.setLevel(Level.INFO);
            configured = true;
        } catch (IOException e) {
            ROOT.log(Level.WARNING, "No se pudo inicializar el archivo de log; se usará la consola.", e);
        }
    }

    public static Logger get(Class<?> type) {
        return Logger.getLogger(type.getName());
    }
}
