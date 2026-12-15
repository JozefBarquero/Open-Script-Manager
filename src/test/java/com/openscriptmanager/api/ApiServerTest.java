package com.openscriptmanager.api;

import com.openscriptmanager.config.ApiSettings;
import com.openscriptmanager.models.Script;
import com.openscriptmanager.runtime.InterpreterResolver;
import com.openscriptmanager.runtime.LogService;
import com.openscriptmanager.runtime.RunHistoryService;
import com.openscriptmanager.runtime.ScriptRegistry;
import com.openscriptmanager.runtime.ScriptRuntimeService;
import com.openscriptmanager.security.ApiTokenService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ApiServerTest {

    @TempDir
    Path temporaryDirectory;

    private ScriptRuntimeService runtime;
    private ScriptRegistry registry;
    private ApiServer server;
    private HttpClient client;
    private String baseUrl;
    private String token;
    private Script script;

    @BeforeEach
    void startServer() throws Exception {
        System.setProperty("osm.state.dir", temporaryDirectory.resolve("state").toString());
        Path scriptFile = Files.writeString(temporaryDirectory.resolve("api.sh"), "echo api-ok; sleep 10\n");
        script = new Script("API task", "API test", scriptFile.toString());
        registry = new ScriptRegistry();
        registry.replace(List.of(script));

        runtime = new ScriptRuntimeService(
                new LogService(temporaryDirectory.resolve("logs")),
                new InterpreterResolver(),
                new RunHistoryService(temporaryDirectory.resolve("runs.json")),
                Runnable::run);

        ApiTokenService.GeneratedToken generated = ApiTokenService.generate();
        token = generated.token();
        int port = freePort();
        baseUrl = "http://127.0.0.1:" + port + "/api/v1";
        ApiSettings settings = new ApiSettings(true, "127.0.0.1", port, generated.salt(), generated.hash());
        server = new ApiServer(settings, runtime, registry);
        server.start();
        client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop();
        }
        if (runtime != null) {
            runtime.stopAll();
            try {
                Thread.sleep(300);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        if (registry != null) {
            registry.replace(List.of());
        }
        System.clearProperty("osm.state.dir");
    }

    @Test
    void everyEndpointIncludingHealthRequiresAToken() throws Exception {
        assertThat(get("/health", null).statusCode()).isEqualTo(401);
        assertThat(get("/health", "wrong").statusCode()).isEqualTo(401);
        assertThat(get("/health", token).statusCode()).isEqualTo(200);
        assertThat(get("/scripts", null).statusCode()).isEqualTo(401);
        assertThat(get("/scripts", "wrong").statusCode()).isEqualTo(401);
        assertThat(get("/scripts", token).statusCode()).isEqualTo(200);
    }

    @Test
    void addsSecurityHeadersAndAuditsFailedAuthentication() throws Exception {
        HttpResponse<String> unauthorized = get("/scripts", null);

        assertThat(unauthorized.statusCode()).isEqualTo(401);
        assertThat(unauthorized.headers().firstValue("X-Content-Type-Options")).contains("nosniff");
        assertThat(unauthorized.headers().firstValue("X-Frame-Options")).contains("DENY");
        assertThat(unauthorized.headers().firstValue("Referrer-Policy")).contains("no-referrer");
        assertThat(unauthorized.headers().firstValue("Content-Security-Policy"))
                .hasValueSatisfying(value -> assertThat(value).contains("default-src 'none'"));
        assertThat(unauthorized.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(Files.readString(temporaryDirectory.resolve("state").resolve("audit.jsonl")))
                .contains("\"action\":\"auth\"")
                .contains("UNAUTHORIZED");
    }

    @Test
    void listsAndControlsScriptsThroughTheApi() throws Exception {
        HttpResponse<String> start = post("/scripts/" + script.getId() + "/start");
        assertThat(start.statusCode()).isEqualTo(200);
        assertThat(start.body()).contains("STARTED");

        awaitContainsLog("api-ok");
        assertThat(get("/scripts/" + script.getId() + "/status", token).body()).contains("RUNNING");

        HttpResponse<String> stop = post("/scripts/" + script.getId() + "/stop");
        assertThat(stop.statusCode()).isEqualTo(202);

        await(() -> runtime.history().list(script.getId(), 1).size() == 1, Duration.ofSeconds(8));
        assertThat(get("/runs?scriptId=" + script.getId(), token).body()).contains("runId");
        assertThat(Files.readString(temporaryDirectory.resolve("state").resolve("audit.jsonl")))
                .contains("start").contains("stop");
        String runId = runtime.history().list(script.getId(), 1).get(0).runId();
        assertThat(get("/runs/" + runId + "/logs", null).statusCode()).isEqualTo(401);
        assertThat(get("/runs/" + runId + "/logs", token).headers().firstValue("Cache-Control"))
                .contains("no-store");
    }

    @Test
    void exposesTheLastLogLines() throws Exception {
        assertThat(post("/scripts/" + script.getId() + "/start").statusCode()).isEqualTo(200);
        awaitContainsLog("api-ok");

        HttpResponse<String> logs = get("/scripts/" + script.getId() + "/logs?tail=50", token);
        assertThat(logs.statusCode()).isEqualTo(200);
        assertThat(logs.body()).contains("api-ok");
    }

    @Test
    void streamsTheLastLogLinesAsServerSentEvents() throws Exception {
        assertThat(post("/scripts/" + script.getId() + "/start").statusCode()).isEqualTo(200);
        awaitContainsLog("api-ok");

        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/scripts/" + script.getId()
                        + "/logs/stream?tail=20"))
                .header("Authorization", "Bearer " + token)
                .GET()
                .build();
        HttpResponse<java.io.InputStream> response = client.send(request,
                HttpResponse.BodyHandlers.ofInputStream());
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                value -> assertThat(value).contains("text/event-stream"));

        try (var reader = new java.io.BufferedReader(new java.io.InputStreamReader(
                response.body(), java.nio.charset.StandardCharsets.UTF_8))) {
            for (int index = 0; index < 20; index++) {
                String line = reader.readLine();
                if (line != null && line.startsWith("data:")) {
                    assertThat(line).contains("api-ok");
                    return;
                }
            }
        }
        throw new AssertionError("No se recibió ningún evento SSE con el log");
    }

    @Test
    void streamsStateEventsWhenAScriptStarts() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/events"))
                .header("Authorization", "Bearer " + token)
                .GET()
                .build();
        HttpResponse<java.io.InputStream> response = client.send(request,
                HttpResponse.BodyHandlers.ofInputStream());
        assertThat(response.statusCode()).isEqualTo(200);

        try (var reader = new java.io.BufferedReader(new java.io.InputStreamReader(
                response.body(), java.nio.charset.StandardCharsets.UTF_8))) {
            assertThat(reader.readLine()).contains("event: ready");
            assertThat(post("/scripts/" + script.getId() + "/start").statusCode()).isEqualTo(200);
            for (int index = 0; index < 30; index++) {
                String line = reader.readLine();
                if (line != null && line.startsWith("data:") && line.contains("STARTED")) {
                    return;
                }
            }
        }
        throw new AssertionError("No se recibió el evento STARTED");
    }

    private void awaitContainsLog(String expected) throws InterruptedException {
        await(() -> {
            try {
                return get("/scripts/" + script.getId() + "/logs?tail=50", token).body().contains(expected);
            } catch (Exception e) {
                return false;
            }
        }, Duration.ofSeconds(8));
    }

    private HttpResponse<String> get(String path, String bearer) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path)).GET();
        authorize(builder, bearer);
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .POST(HttpRequest.BodyPublishers.noBody());
        authorize(builder, token);
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private void authorize(HttpRequest.Builder builder, String bearer) {
        if (bearer != null) {
            builder.header("Authorization", "Bearer " + bearer);
        }
    }

    private int freePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private void await(Check check, Duration timeout) throws InterruptedException {
        Instant deadline = Instant.now().plus(timeout);
        while (Instant.now().isBefore(deadline)) {
            if (check.ok()) {
                return;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Condition was not met within " + timeout);
    }

    @FunctionalInterface
    private interface Check {
        boolean ok();
    }
}
