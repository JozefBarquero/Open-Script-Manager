package com.openscriptmanager.config;

public record ApiSettings(
        boolean enabled,
        String bind,
        int port,
        String tokenSalt,
        String tokenHash) {

    public static final int DEFAULT_PORT = 8765;

    public ApiSettings {
        bind = bind == null || bind.isBlank() ? "127.0.0.1" : bind.trim();
        port = port <= 0 || port > 65_535 ? DEFAULT_PORT : port;
        tokenSalt = tokenSalt == null ? "" : tokenSalt;
        tokenHash = tokenHash == null ? "" : tokenHash;
    }

    public static ApiSettings defaults() {
        return new ApiSettings(false, "127.0.0.1", DEFAULT_PORT, "", "");
    }

    public boolean hasToken() {
        return !tokenSalt.isBlank() && !tokenHash.isBlank();
    }
}
