package com.openscriptmanager.runtime;

import com.openscriptmanager.config.AppPaths;
import com.openscriptmanager.models.Script;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class InterpreterResolver {

    public record LaunchSpec(List<String> command, Path workingDirectory, Map<String, String> environment) {
        public LaunchSpec {
            command = List.copyOf(command);
            environment = environment == null ? Map.of() : Map.copyOf(environment);
        }

        public LaunchSpec(List<String> command, Path workingDirectory) {
            this(command, workingDirectory, Map.of());
        }
    }

    public LaunchSpec resolve(Script script) {
        Path source = Path.of(script.getComando()).toAbsolutePath().normalize();
        if (!Files.isRegularFile(source)) {
            throw new IllegalArgumentException("El archivo del script no existe: " + source);
        }

        String fileName = source.getFileName().toString().toLowerCase(Locale.ROOT);
        List<String> command = new ArrayList<>();
        if (fileName.endsWith(".py")) {
            command.add("python3");
            command.add("-u");
            command.add(source.toString());
        } else if (fileName.endsWith(".sh")) {
            command.add("bash");
            command.add(source.toString());
        } else if (Files.isExecutable(source)) {
            command.add(source.toString());
        } else {
            command.add("bash");
            command.add(source.toString());
        }
        command.addAll(script.getArgumentos());

        Path workingDirectory = resolveWorkingDirectory(script, source);
        if (!Files.isDirectory(workingDirectory)) {
            throw new IllegalArgumentException("El directorio de trabajo no existe: " + workingDirectory);
        }
        Map<String, String> environment = new LinkedHashMap<>(script.getEntorno());
        return new LaunchSpec(command, workingDirectory, environment);
    }

    private Path resolveWorkingDirectory(Script script, Path source) {
        String configured = script.getWorkingDirectory();
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured).toAbsolutePath().normalize();
        }
        return source.getParent() == null ? AppPaths.scriptsDir() : source.getParent();
    }
}
