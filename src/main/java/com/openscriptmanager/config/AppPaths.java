package com.openscriptmanager.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.EnumSet;
import java.util.Set;

/**
 * Resolves the application directories following the XDG Base Directory specification.
 * Each directory can be overridden with a system property, which keeps tests isolated.
 */
public final class AppPaths {

    private static final String APP_DIRECTORY = "open-script-manager";
    private static final Path HOME = Path.of(System.getProperty("user.home"));

    private AppPaths() {
    }

    public static Path configDir() {
        return resolve("osm.config.dir", "XDG_CONFIG_HOME", HOME.resolve(".config"));
    }

    public static Path dataDir() {
        return resolve("osm.data.dir", "XDG_DATA_HOME", HOME.resolve(".local").resolve("share"));
    }

    public static Path cacheDir() {
        return resolve("osm.cache.dir", "XDG_CACHE_HOME", HOME.resolve(".cache"));
    }

    public static Path stateDir() {
        return resolve("osm.state.dir", "XDG_STATE_HOME", HOME.resolve(".local").resolve("state"));
    }

    public static Path settingsFile() {
        return configDir().resolve("settings.json");
    }

    public static Path scriptsFile() {
        return dataDir().resolve("scripts.json");
    }

    public static Path scriptsDir() {
        return dataDir().resolve("scripts");
    }

    public static Path logsDir() {
        return stateDir().resolve("logs");
    }

    public static Path legacyDir() {
        String override = System.getProperty("osm.legacy.dir");
        if (override != null && !override.isBlank()) {
            return Path.of(override).toAbsolutePath().normalize();
        }
        return HOME.resolve(".OpenScriptManager");
    }

    public static Path legacyConfigFile() {
        return legacyDir().resolve("config.dat");
    }

    public static Path legacyScriptsFile() {
        return legacyDir().resolve("scripts.dat");
    }

    public static Path legacyScriptsDir() {
        return legacyDir().resolve("scripts");
    }

    public static void ensureDirectories() throws IOException {
        createPrivateDirectory(configDir());
        createPrivateDirectory(dataDir());
        createPrivateDirectory(cacheDir());
        createPrivateDirectory(stateDir());
        createPrivateDirectory(scriptsDir());
        createPrivateDirectory(logsDir());
    }

    private static Path resolve(String property, String xdgVariable, Path fallbackRoot) {
        String override = System.getProperty(property);
        if (override != null && !override.isBlank()) {
            return Path.of(override).toAbsolutePath().normalize();
        }
        String xdg = System.getenv(xdgVariable);
        Path base = (xdg == null || xdg.isBlank()) ? fallbackRoot : Path.of(xdg);
        return base.resolve(APP_DIRECTORY).toAbsolutePath().normalize();
    }

    private static void createPrivateDirectory(Path directory) throws IOException {
        Files.createDirectories(directory);
        setPermissions(directory, EnumSet.of(
                PosixFilePermission.OWNER_READ,
                PosixFilePermission.OWNER_WRITE,
                PosixFilePermission.OWNER_EXECUTE));
    }

    static void setPermissions(Path path, Set<PosixFilePermission> permissions) {
        try {
            Files.setPosixFilePermissions(path, permissions);
        } catch (UnsupportedOperationException ignored) {
            // Non-POSIX file systems (for example Windows) do not expose these permissions.
        } catch (IOException ignored) {
            // Permission hardening is best effort; the application must still start.
        }
    }
}
