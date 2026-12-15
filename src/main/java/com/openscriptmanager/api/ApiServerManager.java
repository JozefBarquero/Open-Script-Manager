package com.openscriptmanager.api;

import com.openscriptmanager.config.ApiSettings;
import com.openscriptmanager.runtime.ScriptRegistry;
import com.openscriptmanager.runtime.ScriptRuntimeService;
import com.openscriptmanager.security.ApiTokenService;
import com.openscriptmanager.utils.ConfigManager;

import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class ApiServerManager {

    private static final Logger LOG = Logger.getLogger(ApiServerManager.class.getName());

    private final ScriptRuntimeService runtime;
    private final ScriptRegistry registry;
    private volatile ApiServer server;
    private volatile String lastError = "";

    public ApiServerManager(ScriptRuntimeService runtime, ScriptRegistry registry) {
        this.runtime = runtime;
        this.registry = registry;
    }

    public synchronized void startIfEnabled() {
        stop();
        ApiSettings settings = ConfigManager.api;
        if (!settings.enabled()) {
            return;
        }
        if (!settings.hasToken()) {
            lastError = "La API está activa pero no tiene token. Genera uno en Ajustes.";
            LOG.warning(lastError);
            return;
        }
        try {
            ApiServer candidate = new ApiServer(settings, runtime, registry);
            candidate.start();
            server = candidate;
            lastError = "";
        } catch (IOException | RuntimeException e) {
            lastError = e.getMessage() == null ? e.toString() : e.getMessage();
            LOG.log(Level.SEVERE, "No se pudo iniciar la API local", e);
        }
    }

    public synchronized void stop() {
        if (server != null) {
            server.stop();
            server = null;
        }
    }

    public synchronized String rotateToken() {
        ApiTokenService.GeneratedToken generated = ApiTokenService.generate();
        ApiSettings current = ConfigManager.api;
        ConfigManager.setApiSettings(new ApiSettings(
                current.enabled(),
                current.bind(),
                current.port(),
                generated.salt(),
                generated.hash()));
        startIfEnabled();
        AuditLog.record("token-rotate", "-", "local", "OK");
        return generated.token();
    }

    public synchronized void update(boolean enabled, int port) {
        ApiSettings current = ConfigManager.api;
        ConfigManager.setApiSettings(new ApiSettings(
                enabled,
                current.bind(),
                port,
                current.tokenSalt(),
                current.tokenHash()));
        startIfEnabled();
        AuditLog.record("api-config", "-", "local", enabled ? "ENABLED:" + port : "DISABLED");
    }

    public boolean isRunning() {
        return server != null;
    }

    public String lastError() {
        return lastError;
    }

    public String url() {
        return "http://127.0.0.1:" + ConfigManager.api.port() + "/api/v1";
    }
}
