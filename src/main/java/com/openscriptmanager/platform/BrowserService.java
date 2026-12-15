package com.openscriptmanager.platform;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

public final class BrowserService {

    private BrowserService() {
    }

    public static void open(String url) throws IOException {
        String scheme = url == null ? "" : url.toLowerCase(Locale.ROOT);
        if (!scheme.startsWith("http://") && !scheme.startsWith("https://")) {
            throw new IOException("Solo se permiten enlaces HTTP o HTTPS.");
        }

        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        List<String> command;
        if (os.contains("win")) {
            command = List.of("rundll32", "url.dll,FileProtocolHandler", url);
        } else if (os.contains("mac")) {
            command = List.of("open", url);
        } else {
            command = List.of("xdg-open", url);
        }

        try {
            new ProcessBuilder(command).start();
        } catch (IOException firstFailure) {
            if (os.contains("linux")) {
                new ProcessBuilder("gio", "open", url).start();
            } else {
                throw firstFailure;
            }
        }
    }
}
