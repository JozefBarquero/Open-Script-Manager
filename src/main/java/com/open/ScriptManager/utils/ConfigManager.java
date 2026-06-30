package com.open.ScriptManager.utils;

import com.open.ScriptManager.models.Script;
import javafx.collections.ObservableList;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public class ConfigManager {

    private static final String APP_DIR = System.getProperty("user.home") + File.separator + ".OpenScriptManager";
    private static final String SCRIPTS_DIR = APP_DIR + File.separator + "scripts";
    private static final String SCRIPTS_FILE = APP_DIR + File.separator + "scripts.dat";
    private static final String CONFIG_FILE = APP_DIR + File.separator + "config.dat";
    
    public static final String CACHE_DIR = APP_DIR + File.separator + "cache";
    public static boolean minimizarBandeja = false;
    public static boolean usarSimpleIcons = false;
    public static boolean modoOscuro = false;

    public static void init() {
        File dir = new File(APP_DIR);
        if (!dir.exists()) dir.mkdirs();
        File sDir = new File(SCRIPTS_DIR);
        if (!sDir.exists()) sDir.mkdirs();

        File cacheDir = new File(CACHE_DIR);
        if (!cacheDir.exists()) cacheDir.mkdirs();
    }

    public static String getScriptsDir() {
        return SCRIPTS_DIR;
    }

    public static String copiarScript(File originalFile) throws IOException {
        Path dest = Paths.get(SCRIPTS_DIR, originalFile.getName());
        Files.copy(originalFile.toPath(), dest, StandardCopyOption.REPLACE_EXISTING);
        dest.toFile().setExecutable(true);
        return originalFile.getName();
    }

    public static void eliminarScriptFisico(String ruta) {
        try {
            Files.deleteIfExists(Paths.get(ruta));
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static boolean comprobarScript(){
        File configFile = new File(CONFIG_FILE);
        return configFile.exists();
    }

    public static void cargarConfiguracion(ObservableList<Script> listaScripts, ObservableList<String> etiquetasGlobales) {
        File configFile = new File(CONFIG_FILE);
        if (configFile.exists()) {
            try (BufferedReader br = new BufferedReader(new FileReader(configFile))) {
                String line1 = br.readLine();
                if (line1 != null) {
                    modoOscuro = Boolean.parseBoolean(line1.trim());
                }
                String line2 = br.readLine();
                if (line2 != null && !line2.trim().isEmpty()) {
                    etiquetasGlobales.addAll(Arrays.asList(line2.split(",", -1)));
                }
                String line3 = br.readLine();
                if (line3 != null) {
                    minimizarBandeja = Boolean.parseBoolean(line3.trim());
                }
                String line4 = br.readLine();
                if (line4 != null) {
                    usarSimpleIcons = Boolean.parseBoolean(line4.trim());
                }
            } catch (IOException e) {
                e.printStackTrace();
            }
        }

        File sFile = new File(SCRIPTS_FILE);
        if (sFile.exists()) {
            try (BufferedReader br = new BufferedReader(new FileReader(sFile))) {
                String line;
                while ((line = br.readLine()) != null) {
                    String[] parts = line.split("\\|", -1);
                    if (parts.length >= 5) {
                        Script s = new Script(parts[0], parts[1], parts[2]);
                        s.setFavorito(Boolean.parseBoolean(parts[3]));
                        s.setAutoInicio(Boolean.parseBoolean(parts[4]));

                        if (parts.length >= 6 && !parts[5].trim().isEmpty()) {
                            s.getEtiquetas().addAll(Arrays.asList(parts[5].split(",")));
                        }

                        if (parts.length >= 7) {
                            s.setIcono(parts[6].trim());
                        }
                        listaScripts.add(s);
                    }
                }
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }


    public static void guardarConfiguracion(ObservableList<Script> listaScripts, ObservableList<String> etiquetasGlobales) {
        try (BufferedWriter bw = new BufferedWriter(new FileWriter(CONFIG_FILE))) {
            bw.write(String.valueOf(modoOscuro)); bw.newLine();
            bw.write(String.join(",", etiquetasGlobales)); bw.newLine();
            bw.write(String.valueOf(minimizarBandeja)); bw.newLine();
            bw.write(String.valueOf(usarSimpleIcons)); bw.newLine();
        } catch (IOException e) {
            e.printStackTrace();
        }

        try (BufferedWriter bw = new BufferedWriter(new FileWriter(SCRIPTS_FILE))) {
            for (Script s : listaScripts) {
                String etiquetas = String.join(",", s.getEtiquetas());
                String lineaScript = String.format("%s|%s|%s|%b|%b|%s|%s",
                        s.getTitulo(),
                        s.getDescripcion(),
                        s.getComando(),
                        s.isFavorito(),
                        s.isAutoInicio(),
                        etiquetas,
                        s.getIcono() != null ? s.getIcono() : ""
                );
                bw.write(lineaScript);
                bw.newLine();
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}