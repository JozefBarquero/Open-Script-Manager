package com.openscriptmanager.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openscriptmanager.BuildInfo;
import com.openscriptmanager.config.ApiSettings;
import com.openscriptmanager.config.AppPaths;
import com.openscriptmanager.models.Script;
import com.openscriptmanager.runtime.LogService;
import com.openscriptmanager.runtime.RunRecord;
import com.openscriptmanager.runtime.ScriptRegistry;
import com.openscriptmanager.runtime.ScriptRuntimeService;
import com.openscriptmanager.security.ApiTokenService;
import com.openscriptmanager.security.PathGuard;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Local HTTP API. It binds to loopback only and requires a bearer token, because every
 * endpoint can start or stop arbitrary scripts.
 */
public final class ApiServer {

    private static final Logger LOG = Logger.getLogger(ApiServer.class.getName());
    private static final String BASE_PATH = "/api/v1";
    private static final int MAX_REQUEST_BYTES = 64 * 1024;
    private static final int RATE_LIMIT_PER_MINUTE = 120;
    private static final int MAX_CONCURRENT_STREAMS = 16;
    private static final long AUTH_FAILURE_AUDIT_INTERVAL_MILLIS = 60_000;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final ApiSettings settings;
    private final ScriptRuntimeService runtime;
    private final ScriptRegistry registry;
    private final Map<String, RateWindow> rateWindows = new ConcurrentHashMap<>();
    private final Map<String, Long> lastAuthFailureAudit = new ConcurrentHashMap<>();
    private final AtomicInteger activeStreams = new AtomicInteger();
    private HttpServer server;
    private ExecutorService executor;

    public ApiServer(ApiSettings settings, ScriptRuntimeService runtime, ScriptRegistry registry) {
        this.settings = settings;
        this.runtime = runtime;
        this.registry = registry;
    }

    public void start() throws IOException {
        InetAddress address = InetAddress.getByName(settings.bind());
        if (!address.isLoopbackAddress()) {
            throw new IOException("La API solo puede escuchar en loopback (127.0.0.1 o ::1).");
        }
        server = HttpServer.create(new InetSocketAddress(address, settings.port()), 0);
        executor = Executors.newVirtualThreadPerTaskExecutor();
        server.setExecutor(executor);
        server.createContext(BASE_PATH, this::handle);
        server.start();
        LOG.info(() -> "API local escuchando en " + settings.bind() + ":" + settings.port());
    }

    public void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }

    private void handle(HttpExchange exchange) {
        try {
            applySecurityHeaders(exchange);
            String path = exchange.getRequestURI().getPath();
            if (!settings.hasToken()) {
                sendJson(exchange, 503, error("La API no tiene un token configurado."));
                return;
            }
            if (!authorized(exchange)) {
                recordAuthFailure(exchange);
                exchange.getResponseHeaders().set("WWW-Authenticate", "Bearer");
                sendJson(exchange, 401, error("Token ausente o inválido."));
                return;
            }
            if (!rateAllowed(exchange)) {
                exchange.getResponseHeaders().set("Retry-After", "60");
                sendJson(exchange, 429, error("Demasiadas solicitudes."));
                return;
            }
            if (path.equals(BASE_PATH + "/health")) {
                requireMethod(exchange, exchange.getRequestMethod(), "GET");
                sendJson(exchange, 200, Map.of("status", "ok", "version", BuildInfo.version()));
                return;
            }
            if (contentLength(exchange) > MAX_REQUEST_BYTES) {
                sendJson(exchange, 413, error("La solicitud excede el tamaño permitido."));
                return;
            }
            route(exchange, path);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Error de E/S en la API", e);
        } catch (RuntimeException e) {
            LOG.log(Level.SEVERE, "Error no controlado en la API", e);
            try {
                sendJson(exchange, 500, error("Error interno."));
            } catch (IOException ignored) {
                // The client already disconnected.
            }
        } finally {
            exchange.close();
        }
    }

    private void route(HttpExchange exchange, String path) throws IOException {
        String relative = path.substring(BASE_PATH.length());
        if (relative.startsWith("/")) {
            relative = relative.substring(1);
        }
        String[] parts = relative.isEmpty() ? new String[0] : relative.split("/");
        String method = exchange.getRequestMethod();

        if (parts.length == 1 && parts[0].equals("scripts")) {
            requireMethod(exchange, method, "GET");
            sendJson(exchange, 200, summaries());
            return;
        }
        if (parts.length == 1 && parts[0].equals("events")) {
            requireMethod(exchange, method, "GET");
            streamEvents(exchange);
            return;
        }
        if (parts.length == 2 && parts[0].equals("scripts")) {
            requireMethod(exchange, method, "GET");
            Script script = findScript(parts[1]);
            if (script == null) {
                sendJson(exchange, 404, error("Script no encontrado."));
                return;
            }
            sendJson(exchange, 200, detail(script));
            return;
        }
        if (parts.length == 3 && parts[0].equals("scripts")) {
            Script script = findScript(parts[1]);
            if (script == null) {
                sendJson(exchange, 404, error("Script no encontrado."));
                return;
            }
            String action = parts[2];
            if (action.equals("logs")) {
                requireMethod(exchange, method, "GET");
                logs(exchange, script);
                return;
            }
            if (action.equals("status")) {
                requireMethod(exchange, method, "GET");
                sendJson(exchange, 200, status(script));
                return;
            }
            if (action.equals("start") || action.equals("stop") || action.equals("restart")
                    || action.equals("toggle")) {
                requireMethod(exchange, method, "POST");
                control(exchange, script, action);
                return;
            }
            sendJson(exchange, 404, error("Ruta no encontrada."));
            return;
        }
        if (parts.length == 4 && parts[0].equals("scripts") && parts[2].equals("logs")
                && parts[3].equals("stream")) {
            requireMethod(exchange, method, "GET");
            Script script = findScript(parts[1]);
            if (script == null) {
                sendJson(exchange, 404, error("Script no encontrado."));
                return;
            }
            streamLogs(exchange, script);
            return;
        }
        if (parts.length == 1 && parts[0].equals("runs")) {
            requireMethod(exchange, method, "GET");
            String scriptId = queryParam(exchange, "scriptId", null);
            int limit = intParam(exchange, "limit", 100, 1, 500);
            sendJson(exchange, 200, runtime.history().list(scriptId, limit));
            return;
        }
        if (parts.length == 2 && parts[0].equals("runs")) {
            requireMethod(exchange, method, "GET");
            RunRecord run = runtime.history().find(parts[1]);
            if (run == null) {
                sendJson(exchange, 404, error("Ejecución no encontrada."));
                return;
            }
            sendJson(exchange, 200, run);
            return;
        }
        if (parts.length == 3 && parts[0].equals("runs") && parts[2].equals("logs")) {
            requireMethod(exchange, method, "GET");
            runLogs(exchange, parts[1]);
            return;
        }
        sendJson(exchange, 404, error("Ruta no encontrada."));
    }

    private void control(HttpExchange exchange, Script script, String action) throws IOException {
        String remote = exchange.getRemoteAddress().getAddress().getHostAddress();
        switch (action) {
            case "start" -> {
                ScriptRuntimeService.StartResult result = runtime.start(script, "API");
                int status = switch (result.status()) {
                    case STARTED -> 200;
                    case ALREADY_RUNNING, DISABLED -> 409;
                    case FAILED -> 500;
                };
                AuditLog.record(action, script.getId(), remote, result.status().name());
                sendJson(exchange, status, Map.of(
                        "id", script.getId(),
                        "status", result.status().name(),
                        "message", result.message(),
                        "state", state(script)));
            }
            case "stop" -> {
                boolean stopped = runtime.stop(script);
                AuditLog.record(action, script.getId(), remote, stopped ? "STOPPING" : "NOT_RUNNING");
                sendJson(exchange, stopped ? 202 : 409, Map.of(
                        "id", script.getId(),
                        "stopped", stopped,
                        "state", stopped ? "STOPPING" : "IDLE"));
            }
            case "restart" -> {
                ScriptRuntimeService.StartResult result = runtime.restart(script, "API");
                int status = result.started() ? 200 : 500;
                AuditLog.record(action, script.getId(), remote, result.status().name());
                sendJson(exchange, status, Map.of(
                        "id", script.getId(),
                        "status", result.status().name(),
                        "message", result.message(),
                        "state", state(script)));
            }
            case "toggle" -> {
                boolean started = runtime.toggle(script, "API");
                AuditLog.record(action, script.getId(), remote, started ? "STARTED" : "STOPPED");
                sendJson(exchange, 200, Map.of(
                        "id", script.getId(),
                        "started", started,
                        "state", state(script)));
            }
            default -> sendJson(exchange, 404, error("Acción no soportada."));
        }
    }

    private void logs(HttpExchange exchange, Script script) throws IOException {
        int tail = intParam(exchange, "tail", 200, 1, 2000);
        List<String> lines = runtime.logs().tailLatest(script.getId(), tail);
        byte[] body = (String.join("\n", lines) + (lines.isEmpty() ? "" : "\n"))
                .getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(200, body.length == 0 ? -1 : body.length);
        if (body.length > 0) {
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(body);
            }
        }
    }

    private void runLogs(HttpExchange exchange, String runId) throws IOException {
        RunRecord run = runtime.history().find(runId);
        if (run == null || run.logFile() == null || run.logFile().isBlank()) {
            sendJson(exchange, 404, error("Log no encontrado."));
            return;
        }
        Path logFile;
        try {
            logFile = PathGuard.requireInside(AppPaths.logsDir(), Path.of(run.logFile()));
        } catch (SecurityException e) {
            sendJson(exchange, 403, error("Ruta de log no permitida."));
            return;
        }
        int tail = intParam(exchange, "tail", 1000, 1, 5000);
        List<String> lines = runtime.logs().readTail(logFile, tail);
        byte[] body = (String.join("\n", lines) + (lines.isEmpty() ? "" : "\n"))
                .getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(200, body.length == 0 ? -1 : body.length);
        if (body.length > 0) {
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(body);
            }
        }
    }

    private void streamLogs(HttpExchange exchange, Script script) throws IOException {
        if (!acquireStreamSlot(exchange)) {
            return;
        }
        try {
            Headers headers = exchange.getResponseHeaders();
            headers.set("Content-Type", "text/event-stream; charset=utf-8");
            headers.set("Cache-Control", "no-store");
            headers.set("Connection", "keep-alive");
            headers.set("X-Accel-Buffering", "no");
            exchange.sendResponseHeaders(200, 0);

            try (OutputStream output = exchange.getResponseBody()) {
                int initialTail = intParam(exchange, "tail", 50, 1, 500);
                for (String line : runtime.logs().tailLatest(script.getId(), initialTail)) {
                    writeLogEvent(output, 0, line);
                }
                long lastSequence = runtime.logs().currentSequence(script.getId());
                long lastPing = System.currentTimeMillis();
                while (!Thread.currentThread().isInterrupted()) {
                    List<LogService.LogLine> lines = runtime.logs().since(script.getId(), lastSequence);
                    for (LogService.LogLine line : lines) {
                        writeLogEvent(output, line.sequence(), line.text());
                        lastSequence = line.sequence();
                    }
                    if (System.currentTimeMillis() - lastPing > 15_000) {
                        output.write(": ping\n\n".getBytes(StandardCharsets.UTF_8));
                        output.flush();
                        lastPing = System.currentTimeMillis();
                    }
                    output.flush();
                    Thread.sleep(500);
                }
            } catch (IOException e) {
                LOG.log(Level.FINE, "Cliente SSE desconectado", e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        } finally {
            activeStreams.decrementAndGet();
        }
    }

    private void streamEvents(HttpExchange exchange) throws IOException {
        if (!acquireStreamSlot(exchange)) {
            return;
        }
        BlockingQueue<ScriptRuntimeService.ScriptEvent> queue = new LinkedBlockingQueue<>();
        Consumer<ScriptRuntimeService.ScriptEvent> listener = queue::offer;
        try {
            Headers headers = exchange.getResponseHeaders();
            headers.set("Content-Type", "text/event-stream; charset=utf-8");
            headers.set("Cache-Control", "no-store");
            headers.set("Connection", "keep-alive");
            headers.set("X-Accel-Buffering", "no");
            exchange.sendResponseHeaders(200, 0);

            runtime.addListener(listener);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write("event: ready\ndata: {}\n\n".getBytes(StandardCharsets.UTF_8));
                output.flush();
                long lastPing = System.currentTimeMillis();
                while (!Thread.currentThread().isInterrupted()) {
                    ScriptRuntimeService.ScriptEvent event = queue.poll(1, TimeUnit.SECONDS);
                    if (event != null) {
                        Map<String, Object> payload = new LinkedHashMap<>();
                        payload.put("type", event.type());
                        payload.put("scriptId", event.scriptId());
                        payload.put("state", event.state());
                        payload.put("runId", event.runId());
                        payload.put("timestamp", event.timestamp());
                        payload.put("exitCode", event.exitCode());
                        output.write("event: state\n".getBytes(StandardCharsets.UTF_8));
                        output.write("data: ".getBytes(StandardCharsets.UTF_8));
                        output.write(MAPPER.writeValueAsBytes(payload));
                        output.write("\n\n".getBytes(StandardCharsets.UTF_8));
                        output.flush();
                    }
                    if (System.currentTimeMillis() - lastPing > 15_000) {
                        output.write(": ping\n\n".getBytes(StandardCharsets.UTF_8));
                        output.flush();
                        lastPing = System.currentTimeMillis();
                    }
                }
            } catch (IOException e) {
                LOG.log(Level.FINE, "Cliente de eventos desconectado", e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                runtime.removeListener(listener);
            }
        } finally {
            activeStreams.decrementAndGet();
        }
    }

    private boolean acquireStreamSlot(HttpExchange exchange) throws IOException {
        if (activeStreams.incrementAndGet() <= MAX_CONCURRENT_STREAMS) {
            return true;
        }
        activeStreams.decrementAndGet();
        exchange.getResponseHeaders().set("Retry-After", "5");
        sendJson(exchange, 503, error("Demasiadas conexiones SSE."));
        return false;
    }

    private void applySecurityHeaders(HttpExchange exchange) {
        Headers headers = exchange.getResponseHeaders();
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("X-Frame-Options", "DENY");
        headers.set("Referrer-Policy", "no-referrer");
        headers.set("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'");
        headers.set("Cache-Control", "no-store");
    }

    private void recordAuthFailure(HttpExchange exchange) {
        String remote = exchange.getRemoteAddress().getAddress().getHostAddress();
        long now = System.currentTimeMillis();
        lastAuthFailureAudit.compute(remote, (key, previous) -> {
            if (previous == null || now - previous >= AUTH_FAILURE_AUDIT_INTERVAL_MILLIS) {
                AuditLog.record("auth", "-", remote, "UNAUTHORIZED");
                return now;
            }
            return previous;
        });
    }

    private void writeLogEvent(OutputStream output, long sequence, String line) throws IOException {        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sequence", sequence);
        payload.put("line", line);
        byte[] data = MAPPER.writeValueAsBytes(payload);
        output.write("event: log\n".getBytes(StandardCharsets.UTF_8));
        output.write("data: ".getBytes(StandardCharsets.UTF_8));
        output.write(data);
        output.write("\n\n".getBytes(StandardCharsets.UTF_8));
    }

    private Map<String, Object> summaries() {
        List<Map<String, Object>> summaries = new ArrayList<>();
        for (Script script : registry.list()) {
            summaries.add(summary(script));
        }
        return Map.of("scripts", summaries);
    }

    private Map<String, Object> summary(Script script) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", script.getId());
        map.put("name", script.getTitulo());
        map.put("description", script.getDescripcion());
        map.put("tags", script.getEtiquetas());
        map.put("favorite", script.isFavorito());
        map.put("autoStart", script.isAutoInicio());
        map.put("enabled", script.isHabilitado());
        map.put("timeoutSeconds", script.getTimeoutSeconds());
        map.put("state", state(script));
        map.put("pid", runtime.currentRun(script.getId()).map(ScriptRuntimeService.RunningProcessInfo::pid).orElse(null));
        map.put("lastExitCode", runtime.lastExitCode(script.getId()));
        map.put("logAvailable", runtime.logs().latestLog(script.getId()) != null);
        return map;
    }

    private Map<String, Object> detail(Script script) {
        Map<String, Object> map = summary(script);
        map.put("workingDirectory", script.getWorkingDirectory());
        map.put("arguments", script.getArgumentos());
        map.put("contentHash", script.getContentHash());
        return map;
    }

    private Map<String, Object> status(Script script) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", script.getId());
        map.put("state", state(script));
        map.put("pid", runtime.currentRun(script.getId()).map(ScriptRuntimeService.RunningProcessInfo::pid).orElse(null));
        map.put("lastExitCode", runtime.lastExitCode(script.getId()));
        map.put("running", runtime.isRunning(script.getId()));
        return map;
    }

    private String state(Script script) {
        return runtime.isRunning(script.getId()) ? "RUNNING" : "IDLE";
    }

    private Script findScript(String id) {
        return registry.find(id).orElse(null);
    }

    private Map<String, Object> error(String message) {
        return Map.of("error", message);
    }

    private void requireMethod(HttpExchange exchange, String actual, String expected) throws IOException {
        if (!actual.equals(expected)) {
            exchange.getResponseHeaders().set("Allow", expected);
            sendJson(exchange, 405, error("Método no permitido."));
            throw new IOException("Método no permitido");
        }
    }

    private boolean authorized(HttpExchange exchange) {
        String header = exchange.getRequestHeaders().getFirst("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            return false;
        }
        return ApiTokenService.verify(header.substring("Bearer ".length()).trim(), settings);
    }

    private boolean rateAllowed(HttpExchange exchange) {
        String key = exchange.getRemoteAddress().getAddress().getHostAddress();
        long now = System.currentTimeMillis();
        RateWindow window = rateWindows.computeIfAbsent(key, ignored -> new RateWindow(now));
        synchronized (window) {
            if (now - window.start > 60_000) {
                window.start = now;
                window.count = 0;
            }
            if (window.count >= RATE_LIMIT_PER_MINUTE) {
                return false;
            }
            window.count++;
            return true;
        }
    }

    private int contentLength(HttpExchange exchange) {
        String value = exchange.getRequestHeaders().getFirst("Content-Length");
        if (value == null) {
            return 0;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return MAX_REQUEST_BYTES + 1;
        }
    }

    private String queryParam(HttpExchange exchange, String name, String fallback) {
        String query = exchange.getRequestURI().getQuery();
        if (query == null || query.isBlank()) {
            return fallback;
        }
        for (String pair : query.split("&")) {
            String[] parts = pair.split("=", 2);
            if (parts[0].equals(name) && parts.length == 2) {
                return parts[1];
            }
        }
        return fallback;
    }

    private int intParam(HttpExchange exchange, String name, int fallback, int min, int max) {
        try {
            int value = Integer.parseInt(queryParam(exchange, name, String.valueOf(fallback)));
            return Math.max(min, Math.min(max, value));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private void sendJson(HttpExchange exchange, int status, Object body) throws IOException {
        byte[] bytes = MAPPER.writeValueAsBytes(body);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    private static final class RateWindow {
        private long start;
        private int count;

        private RateWindow(long start) {
            this.start = start;
        }
    }
}
