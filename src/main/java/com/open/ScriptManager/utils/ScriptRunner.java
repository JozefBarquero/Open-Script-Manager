package com.open.ScriptManager.utils;

import com.open.ScriptManager.models.Script;
import javafx.application.Platform;
import java.io.File;

public class ScriptRunner {

    public static void ejecutar(Script script) {
        new Thread(() -> {
            Platform.runLater(() -> script.setEnEjecucion(true));

            try {
                String safeName = script.getTitulo().replaceAll("[^a-zA-Z0-9.-]", "_");
                File logFile = File.createTempFile("scriptmgr_" + safeName + "_", ".log");
                logFile.deleteOnExit();

                Platform.runLater(() -> script.setLogFilePath(logFile.getAbsolutePath()));

                String comando = script.getComando().trim();

                // Si es un .py y el comando no empieza explícitamente con "python", lo ensamblamos.
                if (comando.toLowerCase().endsWith(".py") && !comando.toLowerCase().startsWith("python")) {
                    comando = "python3 -u \"" + comando + "\"";
                }

                // Delegamos la ejecución a bash para que expanda correctamente las rutas.
                ProcessBuilder processBuilder = new ProcessBuilder("bash", "-c", comando);

                // Fuerza a Python a escribir los logs al instante sin importar cómo se haya invocado.
                processBuilder.environment().put("PYTHONUNBUFFERED", "1");

                processBuilder.redirectErrorStream(true);
                processBuilder.redirectOutput(logFile);

                Process process = processBuilder.start();
                script.setProcess(process);

                long pid = process.pid();
                System.out.println("[" + script.getTitulo() + "] Corriendo con PID: " + pid + " | Log: " + logFile.getAbsolutePath());

                Platform.runLater(() -> script.setPid(pid));

                int exitCode = process.waitFor();
                System.out.println("[" + script.getTitulo() + "] finalizado con código: " + exitCode);

            } catch (Exception e) {
                e.printStackTrace();
            } finally {
                Platform.runLater(() -> {
                    script.setEnEjecucion(false);
                    script.setPid(-1);
                    script.setProcess(null);
                });
            }
        }).start();
    }
}