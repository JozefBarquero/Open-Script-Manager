package com.openscriptmanager.config;

import java.util.List;

public record SettingsRecord(
        int schemaVersion,
        boolean darkMode,
        boolean minimizeToTray,
        boolean simpleIcons,
        List<String> globalTags,
        WindowState window,
        ApiSettings api,
        boolean notifications) {

    public static final int CURRENT_SCHEMA = 3;

    public SettingsRecord {
        if (schemaVersion <= 0) {
            schemaVersion = CURRENT_SCHEMA;
        }
        globalTags = globalTags == null ? List.of() : List.copyOf(globalTags);
        window = window == null ? WindowState.defaults() : window;
        api = api == null ? ApiSettings.defaults() : api;
    }

    public SettingsRecord(int schemaVersion, boolean darkMode, boolean minimizeToTray, boolean simpleIcons,
                          List<String> globalTags, WindowState window, ApiSettings api) {
        this(schemaVersion, darkMode, minimizeToTray, simpleIcons, globalTags, window, api, false);
    }

    public SettingsRecord(int schemaVersion, boolean darkMode, boolean minimizeToTray, boolean simpleIcons,
                          List<String> globalTags, WindowState window) {
        this(schemaVersion, darkMode, minimizeToTray, simpleIcons, globalTags, window,
                ApiSettings.defaults(), false);
    }

    public static SettingsRecord defaults() {
        return new SettingsRecord(CURRENT_SCHEMA, false, false, false, List.of(),
                WindowState.defaults(), ApiSettings.defaults(), false);
    }

    public record WindowState(double x, double y, double width, double height, boolean maximized) {
        public static WindowState defaults() {
            return new WindowState(-1, -1, 1100, 700, false);
        }
    }
}
