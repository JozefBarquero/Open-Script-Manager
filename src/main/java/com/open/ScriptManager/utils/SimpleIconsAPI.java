package com.open.ScriptManager.utils;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SimpleIconsAPI {
    
    public static List<String> obtenerNombresIconos() {
        List<String> nombres = new ArrayList<>();
        File cacheJson = new File(ConfigManager.CACHE_DIR, "simple-icons-cdn.json");

        try {
            if (!cacheJson.exists()) {

                String version = "latest";
                URL resolveUrl = new URL("https://data.jsdelivr.com/v1/package/resolve/npm/simple-icons@latest");
                HttpURLConnection resolveConn = (HttpURLConnection) resolveUrl.openConnection();
                resolveConn.setRequestProperty("User-Agent", "Mozilla/5.0");

                if (resolveConn.getResponseCode() == 200) {
                    try (InputStream in = resolveConn.getInputStream()) {
                        String versionJson = new String(in.readAllBytes());
                        Matcher vMatcher = Pattern.compile("\"version\"\\s*:\\s*\"([^\"]+)\"").matcher(versionJson);
                        if (vMatcher.find()) {
                            version = vMatcher.group(1);
                        }
                    }
                }

                URL url = new URL("https://data.jsdelivr.com/v1/package/npm/simple-icons@" + version + "/flat");
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestProperty("User-Agent", "Mozilla/5.0");

                try (InputStream in = conn.getInputStream()) {
                    Files.copy(in, cacheJson.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
            }

            String json = Files.readString(cacheJson.toPath());

            Pattern p = Pattern.compile("\"/icons/([^\"]+)\\.svg\"");
            Matcher m = p.matcher(json);

            while (m.find()) {
                nombres.add(m.group(1));
            }
        } catch (Exception e) {
            System.err.println("Error al obtener la lista de iconos: " + e.getMessage());
        }
        return nombres;
    }

    public static String getSvgPath(String slug) {
        if (slug == null || slug.isEmpty()) return null;

        slug = slug.trim().toLowerCase();

        File cacheFile = new File(ConfigManager.CACHE_DIR, slug + ".txt");
        if (cacheFile.exists()) {
            try { return Files.readString(cacheFile.toPath()); } catch (Exception e) {}
        }

        try {
            URL url = new URL("https://cdn.simpleicons.org/" + slug);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");

            if (conn.getResponseCode() == 200) {
                try (InputStream in = conn.getInputStream()) {
                    String svgStr = new String(in.readAllBytes());

                    Matcher m = Pattern.compile("d=\"([^\"]+)\"").matcher(svgStr);
                    if (m.find()) {
                        String path = m.group(1);
                        Files.writeString(cacheFile.toPath(), path);
                        return path;
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("No se pudo cargar el icono: " + slug);
        }
        return null;
    }


    public static String analizarScriptParaIcono(File script) {
        if (!ConfigManager.usarSimpleIcons || script == null || !script.exists()) return null;

        String[] keywords = {"cloudflare", "docker", "python", "java", "nodedotjs", "ubuntu", "debian", "github", "gnubash", "linux", "php", "javascript", "mysql", "mongodb"};

        try (BufferedReader br = new BufferedReader(new FileReader(script))) {
            String line;
            int lineasLeidas = 0;

            while ((line = br.readLine()) != null && lineasLeidas < 150) {
                String l = line.toLowerCase();
                for (String kw : keywords) {
                    if (l.contains(kw)) return kw;
                }

                if (l.contains("node ")) return "nodedotjs";
                if (l.contains("bash ") || l.contains("#!/bin/bash")) return "gnubash";

                lineasLeidas++;
            }
        } catch (Exception e) {
        }
        return null;
    }
}