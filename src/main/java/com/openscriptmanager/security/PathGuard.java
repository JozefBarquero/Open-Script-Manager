package com.openscriptmanager.security;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

public final class PathGuard {

    private PathGuard() {
    }

    public static Path requireInside(Path root, Path candidate) {
        Path normalizedRoot = root.toAbsolutePath().normalize();
        Path normalized = candidate.toAbsolutePath().normalize();
        if (!normalized.startsWith(normalizedRoot)) {
            throw new SecurityException("La ruta está fuera del directorio permitido: " + candidate);
        }
        Path parent = normalized.getParent();
        if (parent != null) {
            try {
                Path realRoot = normalizedRoot.toRealPath();
                Path realParent = parent.toRealPath();
                if (!realParent.startsWith(realRoot)) {
                    throw new SecurityException("La ruta escapa del directorio permitido mediante un enlace: " + candidate);
                }
            } catch (IOException e) {
                throw new SecurityException("No se pudo verificar la ruta: " + candidate, e);
            }
        }
        if (Files.isSymbolicLink(normalized)) {
            throw new SecurityException("No se permiten enlaces simbólicos: " + candidate);
        }
        return normalized;
    }

    public static void deleteFileInside(Path root, Path candidate) throws IOException {
        Path target = requireInside(root, candidate);
        if (!Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        if (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Solo se pueden eliminar archivos regulares: " + target);
        }
        Files.delete(target);
    }

    public static boolean isExecutableRegularFile(Path path) {
        return Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) && Files.isExecutable(path);
    }

    public static String sanitizeFileName(String originalName) {
        String name = Path.of(originalName).getFileName().toString();
        String sanitized = name.replaceAll("[^A-Za-z0-9._-]", "_");
        if (sanitized.isBlank() || sanitized.equals(".") || sanitized.equals("..")) {
            return "script";
        }
        return sanitized;
    }

    public static Path uniqueDestination(Path directory, String originalName) {
        String safeName = sanitizeFileName(originalName);
        Path candidate = directory.resolve(safeName);
        int suffix = 1;
        while (Files.exists(candidate, LinkOption.NOFOLLOW_LINKS)) {
            int dot = safeName.lastIndexOf('.');
            String base = dot > 0 ? safeName.substring(0, dot) : safeName;
            String extension = dot > 0 ? safeName.substring(dot) : "";
            candidate = directory.resolve(base + "-" + suffix + extension);
            suffix++;
        }
        return candidate;
    }
}
