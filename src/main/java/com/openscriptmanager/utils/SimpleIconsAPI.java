package com.openscriptmanager.utils;

import com.openscriptmanager.BuildInfo;
import com.openscriptmanager.config.AppLog;
import com.openscriptmanager.config.AppPaths;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermission;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Semaphore;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class SimpleIconsAPI {

    private static final Logger LOG = AppLog.get(SimpleIconsAPI.class);
    private static final int CONNECT_TIMEOUT_MILLIS = 5_000;
    private static final int READ_TIMEOUT_MILLIS = 10_000;
    private static final int MAX_LIST_BYTES = 5 * 1024 * 1024;
    private static final int MAX_SVG_BYTES = 256 * 1024;
    private static final Duration LIST_TTL = Duration.ofDays(7);
    private static final Duration SVG_TTL = Duration.ofDays(30);
    private static final Pattern SLUG = Pattern.compile("[a-z0-9-]{1,64}");
    private static final Pattern SVG_PATH = Pattern.compile("d=\"([^\"]+)\"");
    private static final Semaphore NETWORK = new Semaphore(4);

    private SimpleIconsAPI() {
    }

    public static List<String> obtenerNombresIconos() {
        Path cache = AppPaths.cacheDir().resolve("simple-icons-cdn.json");
        try {
            if (isFresh(cache, LIST_TTL)) {
                return parseNames(Files.readString(cache, StandardCharsets.UTF_8));
            }
            String json = downloadList();
            if (json == null) {
                return isFresh(cache, Duration.ofDays(365)) ? parseNames(Files.readString(cache)) : List.of();
            }
            Files.writeString(cache, json, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            harden(cache);
            return parseNames(json);
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.WARNING, "No se pudo obtener la lista de iconos", e);
            return List.of();
        }
    }

    public static String getSvgPath(String slug) {
        if (slug == null || !SLUG.matcher(slug.trim().toLowerCase(Locale.ROOT)).matches()) {
            return null;
        }
        String normalized = slug.trim().toLowerCase(Locale.ROOT);
        Path cache = AppPaths.cacheDir().resolve(normalized + ".txt");
        try {
            if (isFresh(cache, SVG_TTL)) {
                return Files.readString(cache, StandardCharsets.UTF_8);
            }
            String path = downloadSvgPath(normalized);
            if (path != null) {
                Files.writeString(cache, path, StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
                harden(cache);
            }
            return path;
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.FINE, "No se pudo cargar el icono " + normalized, e);
            return null;
        }
    }

    public static String analizarScriptParaIcono(File script) {
        if (!ConfigManager.usarSimpleIcons || script == null || !script.isFile()) {
            return null;
        }
        String[] keywords = {"cloudflare", "docker", "python", "java", "nodedotjs", "ubuntu", "debian",
                "github", "gnubash", "linux", "php", "javascript", "mysql", "mongodb"};
        try (BufferedReader reader = Files.newBufferedReader(script.toPath(), StandardCharsets.UTF_8)) {
            String line;
            int linesRead = 0;
            while ((line = reader.readLine()) != null && linesRead < 150) {
                String lower = line.toLowerCase(Locale.ROOT);
                for (String keyword : keywords) {
                    if (lower.contains(keyword)) {
                        return keyword;
                    }
                }
                if (lower.contains("node ")) {
                    return "nodedotjs";
                }
                if (lower.contains("bash ") || lower.contains("#!/bin/bash")) {
                    return "gnubash";
                }
                linesRead++;
            }
        } catch (IOException e) {
            LOG.log(Level.FINE, "No se pudo analizar el script " + script, e);
        }
        return null;
    }

    private static String downloadList() throws IOException {
        NETWORK.acquireUninterruptibly();
        try {
            String version = resolveLatestVersion();
            String url = "https://data.jsdelivr.com/v1/package/npm/simple-icons@" + version + "/flat";
            return download(url, MAX_LIST_BYTES);
        } finally {
            NETWORK.release();
        }
    }

    private static String resolveLatestVersion() {
        try {
            String json = download("https://data.jsdelivr.com/v1/package/resolve/npm/simple-icons@latest", 64 * 1024);
            if (json == null) {
                return "latest";
            }
            Matcher matcher = Pattern.compile("\"version\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
            return matcher.find() ? matcher.group(1) : "latest";
        } catch (IOException e) {
            return "latest";
        }
    }

    private static String downloadSvgPath(String slug) throws IOException {
        NETWORK.acquireUninterruptibly();
        try {
            String svg = download("https://cdn.simpleicons.org/" + slug, MAX_SVG_BYTES);
            if (svg == null) {
                return null;
            }
            Matcher matcher = SVG_PATH.matcher(svg);
            return matcher.find() ? matcher.group(1) : null;
        } finally {
            NETWORK.release();
        }
    }

    private static String download(String url, int maxBytes) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) URI.create(url).toURL().openConnection();
        connection.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
        connection.setReadTimeout(READ_TIMEOUT_MILLIS);
        connection.setRequestProperty("User-Agent", "OpenScriptManager/" + BuildInfo.version());
        try {
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return null;
            }
            try (InputStream input = connection.getInputStream()) {
                byte[] bytes = input.readNBytes(maxBytes + 1);
                if (bytes.length > maxBytes) {
                    throw new IOException("La respuesta remota excede el tamaño permitido.");
                }
                return new String(bytes, StandardCharsets.UTF_8);
            }
        } finally {
            connection.disconnect();
        }
    }

    private static List<String> parseNames(String json) {
        List<String> names = new ArrayList<>();
        Matcher matcher = Pattern.compile("\"/icons/([^\"]+)\\.svg\"").matcher(json);
        while (matcher.find()) {
            names.add(matcher.group(1));
        }
        return names;
    }

    private static boolean isFresh(Path cache, Duration ttl) throws IOException {
        if (!Files.isRegularFile(cache)) {
            return false;
        }
        Instant modified = Files.getLastModifiedTime(cache).toInstant();
        return modified.plus(ttl).isAfter(Instant.now());
    }

    private static void harden(Path path) {
        try {
            Files.setPosixFilePermissions(path, EnumSet.of(
                    PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE));
        } catch (UnsupportedOperationException ignored) {
            // Non-POSIX file systems keep their platform permissions.
        } catch (IOException e) {
            LOG.log(Level.FINE, "No se pudieron ajustar los permisos de " + path, e);
        }
    }
}
