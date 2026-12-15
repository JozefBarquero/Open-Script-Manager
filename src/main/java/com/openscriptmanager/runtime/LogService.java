package com.openscriptmanager.runtime;

import com.openscriptmanager.config.AppLog;
import com.openscriptmanager.config.AppPaths;
import com.openscriptmanager.models.Script;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermission;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

public final class LogService {

    private static final Logger LOG = AppLog.get(LogService.class);
    private static final int MAX_BUFFERED_LINES = 2_000;
    private static final int MAX_TAIL_LINES = 5_000;
    private static final int MAX_TAIL_BYTES = 2 * 1024 * 1024;
    private static final long MAX_LOG_FILE_BYTES = 10L * 1024 * 1024;
    private static final String TRUNCATED_MARKER =
            "[OSM] salida truncada: se alcanzó el límite de tamaño del log";
    private static final DateTimeFormatter FILE_TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final Path logsRoot;
    private final Map<String, Deque<LogLine>> buffers = new ConcurrentHashMap<>();
    private final Map<String, AtomicLong> sequences = new ConcurrentHashMap<>();

    public LogService(Path logsRoot) {
        this.logsRoot = logsRoot;
    }

    public static LogService defaultService() {
        return new LogService(AppPaths.logsDir());
    }

    public Path createLogFile(Script script) throws IOException {
        Path directory = logsRoot.resolve(safeId(script.getId()));
        Files.createDirectories(directory);
        String fileName = FILE_TIMESTAMP.format(LocalDateTime.now())
                + "-" + UUID.randomUUID().toString().substring(0, 8) + ".log";
        Path file = directory.resolve(fileName);
        Files.createFile(file);
        harden(file);
        return file;
    }

    public void attach(Process process, Path logFile, String scriptId) {
        String key = safeId(scriptId);
        Thread.startVirtualThread(() -> pump(process.getInputStream(), logFile, key));
    }

    public List<String> tail(String scriptId, int maxLines) {
        Deque<LogLine> buffer = buffers.get(safeId(scriptId));
        if (buffer == null) {
            return List.of();
        }
        synchronized (buffer) {
            int limit = Math.max(1, maxLines);
            return buffer.stream().skip(Math.max(0, buffer.size() - limit)).map(LogLine::text).toList();
        }
    }

    public List<LogLine> since(String scriptId, long sequence) {
        Deque<LogLine> buffer = buffers.get(safeId(scriptId));
        if (buffer == null) {
            return List.of();
        }
        synchronized (buffer) {
            return buffer.stream().filter(line -> line.sequence() > sequence).toList();
        }
    }

    public long currentSequence(String scriptId) {
        AtomicLong sequence = sequences.get(safeId(scriptId));
        return sequence == null ? 0 : sequence.get();
    }

    public List<String> tailLatest(String scriptId, int maxLines) {
        Path latest = latestLog(scriptId);
        if (latest == null) {
            return tail(scriptId, maxLines);
        }
        return readTail(latest, maxLines);
    }

    public List<String> readTail(Path logFile, int maxLines) {
        int limit = Math.max(1, Math.min(maxLines, MAX_TAIL_LINES));
        Deque<String> lines = new ArrayDeque<>();
        try {
            long size = Files.size(logFile);
            long start = Math.max(0, size - MAX_TAIL_BYTES);
            byte[] bytes = new byte[(int) (size - start)];
            try (var channel = Files.newByteChannel(logFile, StandardOpenOption.READ)) {
                channel.position(start);
                java.nio.ByteBuffer buffer = java.nio.ByteBuffer.wrap(bytes);
                while (buffer.hasRemaining() && channel.read(buffer) > 0) {
                    // Keep reading until the tail window is filled or EOF is reached.
                }
            }
            String text = new String(bytes, StandardCharsets.UTF_8);
            if (start > 0) {
                int firstNewline = text.indexOf('\n');
                if (firstNewline >= 0) {
                    text = text.substring(firstNewline + 1);
                }
            }
            try (BufferedReader reader = new BufferedReader(new StringReader(text))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (lines.size() >= limit) {
                        lines.removeFirst();
                    }
                    lines.addLast(line);
                }
            }
            return List.copyOf(lines);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "No se pudo leer el log " + logFile, e);
            return List.of();
        }
    }

    public Path latestLog(String scriptId) {
        Path directory = logsRoot.resolve(safeId(scriptId));
        if (!Files.isDirectory(directory)) {
            return null;
        }
        try (Stream<Path> stream = Files.list(directory)) {
            return stream
                    .filter(path -> path.getFileName().toString().endsWith(".log"))
                    .max((left, right) -> Long.compare(lastModified(left), lastModified(right)))
                    .orElse(null);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "No se pudieron listar los logs de " + scriptId, e);
            return null;
        }
    }

    private void pump(java.io.InputStream stream, Path logFile, String scriptId) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
             BufferedWriter writer = Files.newBufferedWriter(logFile, StandardCharsets.UTF_8,
                     StandardOpenOption.APPEND)) {
            long written = Files.exists(logFile) ? Files.size(logFile) : 0;
            boolean truncated = false;
            String line;
            while ((line = reader.readLine()) != null) {
                append(scriptId, line);
                if (truncated) {
                    continue;
                }
                byte[] lineBytes = (line + System.lineSeparator()).getBytes(StandardCharsets.UTF_8);
                if (written + lineBytes.length > MAX_LOG_FILE_BYTES) {
                    writer.write(TRUNCATED_MARKER);
                    writer.newLine();
                    writer.flush();
                    truncated = true;
                    continue;
                }
                writer.write(line);
                writer.newLine();
                writer.flush();
                written += lineBytes.length;
            }
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Se perdió la lectura del log " + logFile, e);
        }
    }

    private void append(String scriptId, String line) {
        Deque<LogLine> buffer = buffers.computeIfAbsent(scriptId, key -> new ArrayDeque<>());
        AtomicLong sequence = sequences.computeIfAbsent(scriptId, key -> new AtomicLong());
        long next = sequence.incrementAndGet();
        synchronized (buffer) {
            if (buffer.size() >= MAX_BUFFERED_LINES) {
                buffer.removeFirst();
            }
            buffer.addLast(new LogLine(next, line));
        }
    }

    private long lastModified(Path path) {
        try {
            return Files.getLastModifiedTime(path).toMillis();
        } catch (IOException e) {
            return 0;
        }
    }

    private void harden(Path file) {
        try {
            Files.setPosixFilePermissions(file, EnumSet.of(
                    PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE));
        } catch (UnsupportedOperationException ignored) {
            // Non-POSIX file systems keep their platform permissions.
        } catch (IOException e) {
            LOG.log(Level.FINE, "No se pudieron ajustar los permisos del log " + file, e);
        }
    }

    private static String safeId(String scriptId) {
        return scriptId == null || scriptId.isBlank()
                ? "unknown"
                : scriptId.replaceAll("[^A-Za-z0-9-]", "_");
    }

    public record LogLine(long sequence, String text) {
    }
}
