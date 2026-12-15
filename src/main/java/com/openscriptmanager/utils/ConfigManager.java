package com.openscriptmanager.utils;

import com.openscriptmanager.config.ApiSettings;
import com.openscriptmanager.config.AppLog;
import com.openscriptmanager.config.AppPaths;
import com.openscriptmanager.config.SettingsRecord;
import com.openscriptmanager.models.Script;
import com.openscriptmanager.persistence.DataStoreException;
import com.openscriptmanager.persistence.LegacyDataMigrator;
import com.openscriptmanager.persistence.ScriptRecord;
import com.openscriptmanager.persistence.ScriptRepository;
import com.openscriptmanager.persistence.SettingsRepository;
import com.openscriptmanager.security.PathGuard;
import javafx.collections.ObservableList;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class ConfigManager {

    private static final Logger LOG = AppLog.get(ConfigManager.class);
    private static final long SAVE_DEBOUNCE_MILLIS = 350;

    public static boolean minimizarBandeja = false;
    public static boolean usarSimpleIcons = false;
    public static boolean modoOscuro = false;
    public static boolean notificaciones = false;
    public static volatile ApiSettings api = ApiSettings.defaults();
    private static volatile SettingsRecord.WindowState windowState = SettingsRecord.WindowState.defaults();
    private static volatile boolean initialized = false;
    private static volatile String lastError = "";
    private static final List<String> loadWarnings = new ArrayList<>();
    private static volatile List<ScriptRecord> lastScriptRecords = List.of();
    private static volatile List<String> lastGlobalTags = List.of();

    private static final ScriptRepository SCRIPT_REPOSITORY = new ScriptRepository(AppPaths.scriptsFile());
    private static final SettingsRepository SETTINGS_REPOSITORY = new SettingsRepository(AppPaths.settingsFile());
    private static final ScheduledExecutorService SAVE_EXECUTOR = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "settings-writer");
        thread.setDaemon(true);
        return thread;
    });
    private static final Object SAVE_LOCK = new Object();
    private static ScheduledFuture<?> pendingSave;

    private ConfigManager() {
    }

    public static void init() {
        if (initialized) {
            return;
        }
        try {
            AppPaths.ensureDirectories();
        } catch (IOException e) {
            throw new DataStoreException("No se pudieron crear los directorios de la aplicación.", e);
        }
        AppLog.configure(AppPaths.logsDir());
        initialized = true;
    }

    public static boolean isFirstRun() {
        return !Files.exists(AppPaths.settingsFile())
                && !Files.exists(AppPaths.scriptsFile())
                && !Files.exists(AppPaths.legacyConfigFile())
                && !Files.exists(AppPaths.legacyScriptsFile());
    }

    public static String getLastError() {
        return lastError;
    }

    public static List<String> getLoadWarnings() {
        return List.copyOf(loadWarnings);
    }

    public static void setWindowState(SettingsRecord.WindowState state) {
        windowState = state == null ? SettingsRecord.WindowState.defaults() : state;
    }

    public static SettingsRecord.WindowState getWindowState() {
        return windowState;
    }

    public static void cargarConfiguracion(ObservableList<Script> listaScripts, ObservableList<String> etiquetasGlobales) {
        init();
        lastError = "";
        loadWarnings.clear();

        SettingsRecord settings = loadSettings();
        modoOscuro = settings.darkMode();
        minimizarBandeja = settings.minimizeToTray();
        usarSimpleIcons = settings.simpleIcons();
        notificaciones = settings.notifications();
        windowState = settings.window();
        api = settings.api();

        List<ScriptRecord> records = loadScripts();
        listaScripts.clear();
        for (ScriptRecord record : records) {
            if (record.name() == null || record.name().isBlank()
                    || record.command() == null || record.command().isBlank()) {
                loadWarnings.add("Se omitió un script porque no tiene nombre o archivo asociado.");
                continue;
            }
            Script script = fromRecord(record);
            listaScripts.add(script);
        }

        Set<String> tags = new LinkedHashSet<>(settings.globalTags());
        for (Script script : listaScripts) {
            tags.addAll(script.getEtiquetas());
        }
        etiquetasGlobales.setAll(tags);
        lastScriptRecords = snapshotScripts(listaScripts);
        lastGlobalTags = List.copyOf(etiquetasGlobales);
    }

    public static void guardarConfiguracion(ObservableList<Script> listaScripts, ObservableList<String> etiquetasGlobales) {
        List<ScriptRecord> records = snapshotScripts(listaScripts);
        lastScriptRecords = records;
        lastGlobalTags = List.copyOf(etiquetasGlobales);
        SettingsRecord settings = snapshotSettings(etiquetasGlobales);
        synchronized (SAVE_LOCK) {
            if (pendingSave != null) {
                pendingSave.cancel(false);
            }
            pendingSave = SAVE_EXECUTOR.schedule(
                    () -> write(records, settings),
                    SAVE_DEBOUNCE_MILLIS,
                    TimeUnit.MILLISECONDS);
        }
    }

    public static void saveNow(ObservableList<Script> listaScripts, ObservableList<String> etiquetasGlobales) {
        List<ScriptRecord> records = snapshotScripts(listaScripts);
        lastScriptRecords = records;
        lastGlobalTags = List.copyOf(etiquetasGlobales);
        SettingsRecord settings = snapshotSettings(etiquetasGlobales);
        synchronized (SAVE_LOCK) {
            if (pendingSave != null) {
                pendingSave.cancel(false);
                pendingSave = null;
            }
            write(records, settings);
        }
    }

    public static String copiarScript(File originalFile) throws IOException {
        if (originalFile == null || !Files.isRegularFile(originalFile.toPath())) {
            throw new IOException("El archivo seleccionado no es un archivo regular.");
        }
        Path destination = PathGuard.uniqueDestination(AppPaths.scriptsDir(), originalFile.getName());
        Files.copy(originalFile.toPath(), destination, StandardCopyOption.COPY_ATTRIBUTES);
        makeExecutable(destination);
        return destination.getFileName().toString();
    }

    public static String getScriptsDir() {
        return AppPaths.scriptsDir().toString();
    }

    public static Script fromRecord(ScriptRecord record) {
        Script script = new Script(record.id(), record.name(),
                record.description() == null ? "" : record.description(), record.command());
        applyTo(script, record);
        return script;
    }

    public static void applyTo(Script script, ScriptRecord record) {
        script.setFavorito(record.favorite());
        script.setAutoInicio(record.autoStart());
        script.setHabilitado(record.enabled());
        script.getEtiquetas().setAll(record.tags().stream()
                .filter(tag -> tag != null && !tag.isBlank())
                .map(String::trim)
                .toList());
        script.setIcono(record.icon());
        script.setContentHash(record.contentHash());
        script.setTimeoutSeconds(record.timeoutSeconds());
        script.setWorkingDirectory(record.workingDirectory());
        script.getArgumentos().setAll(record.arguments());
        script.setScheduleMinutes(record.scheduleMinutes());
        script.getEntorno().clear();
        script.getEntorno().putAll(record.environment());
        script.setRestartOnFailure(record.restartOnFailure());
    }

    public static void setApiSettings(ApiSettings settings) {
        synchronized (SAVE_LOCK) {
            api = settings == null ? ApiSettings.defaults() : settings;
            if (pendingSave != null) {
                pendingSave.cancel(false);
                pendingSave = null;
            }
            try {
                SETTINGS_REPOSITORY.save(new SettingsRecord(
                        SettingsRecord.CURRENT_SCHEMA,
                        modoOscuro,
                        minimizarBandeja,
                        usarSimpleIcons,
                        lastGlobalTags,
                        windowState,
                        api,
                        notificaciones));
            } catch (DataStoreException e) {
                lastError = e.getMessage();
                LOG.log(Level.SEVERE, "No se pudo guardar la configuración de la API", e);
            }
        }
    }

    public static void eliminarScriptFisico(String ruta) {
        lastError = "";
        try {
            PathGuard.deleteFileInside(AppPaths.scriptsDir(), Path.of(ruta));
        } catch (IOException | SecurityException e) {
            LOG.log(Level.WARNING, "No se pudo eliminar el script " + ruta, e);
            lastError = "No se pudo eliminar el archivo del script: " + e.getMessage();
        }
    }

    public static void eliminarSiNoSeUsa(String ruta, List<Script> scripts) {
        try {
            Path path = Path.of(ruta).toAbsolutePath().normalize();
            boolean inUse = scripts.stream()
                    .map(Script::getComando)
                    .filter(command -> command != null && !command.isBlank())
                    .map(command -> Path.of(command).toAbsolutePath().normalize())
                    .anyMatch(path::equals);
            if (!inUse) {
                eliminarScriptFisico(ruta);
            }
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "No se pudo comprobar si el script anterior sigue en uso", e);
        }
    }

    public static Path scriptsDirectory() {
        return AppPaths.scriptsDir();
    }

    public static void refreshContentHash(Script script) {
        try {
            Path path = Path.of(script.getComando());
            if (Files.isRegularFile(path)) {
                script.setContentHash(com.openscriptmanager.security.ContentHasher.sha256(path));
            }
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.FINE, "No se pudo calcular el hash de " + script.getTitulo(), e);
        }
    }

    private static SettingsRecord loadSettings() {
        try {
            Optional<SettingsRecord> legacy = new LegacyDataMigrator().settingsIfNeeded();
            if (legacy.isPresent()) {
                SETTINGS_REPOSITORY.save(legacy.get());
                return legacy.get();
            }
            return SETTINGS_REPOSITORY.load();
        } catch (DataStoreException e) {
            lastError = e.getMessage();
            LOG.log(Level.SEVERE, "Configuración no disponible; se usarán valores por defecto", e);
            return SettingsRecord.defaults();
        }
    }

    private static List<ScriptRecord> loadScripts() {
        LegacyDataMigrator migrator = new LegacyDataMigrator();
        try {
            Optional<List<ScriptRecord>> legacy = migrator.scriptsIfNeeded();
            if (legacy.isPresent()) {
                SCRIPT_REPOSITORY.save(legacy.get());
                loadWarnings.addAll(migrator.warnings());
                return legacy.get();
            }
            return SCRIPT_REPOSITORY.load();
        } catch (DataStoreException e) {
            lastError = e.getMessage();
            LOG.log(Level.SEVERE, "Lista de scripts no disponible", e);
            return List.of();
        }
    }

    private static SettingsRecord snapshotSettings(ObservableList<String> etiquetasGlobales) {
        return new SettingsRecord(
                SettingsRecord.CURRENT_SCHEMA,
                modoOscuro,
                minimizarBandeja,
                usarSimpleIcons,
                List.copyOf(etiquetasGlobales),
                windowState,
                api,
                notificaciones);
    }

    private static List<ScriptRecord> snapshotScripts(ObservableList<Script> scripts) {
        List<ScriptRecord> records = new ArrayList<>(scripts.size());
        for (Script script : scripts) {
            records.add(new ScriptRecord(
                    script.getId(),
                    script.getTitulo(),
                    script.getDescripcion(),
                    script.getComando(),
                    script.isFavorito(),
                    script.isAutoInicio(),
                    script.isHabilitado(),
                    List.copyOf(script.getEtiquetas()),
                    script.getIcono(),
                    script.getContentHash(),
                    script.getTimeoutSeconds(),
                    script.getWorkingDirectory(),
                    List.copyOf(script.getArgumentos()),
                    script.getScheduleMinutes(),
                    java.util.Map.copyOf(script.getEntorno()),
                    script.isRestartOnFailure()));
        }
        return records;
    }

    private static void write(List<ScriptRecord> records, SettingsRecord settings) {
        synchronized (SAVE_LOCK) {
            SettingsRecord effective = new SettingsRecord(
                    settings.schemaVersion(),
                    settings.darkMode(),
                    settings.minimizeToTray(),
                    settings.simpleIcons(),
                    settings.globalTags(),
                    settings.window(),
                    api,
                    settings.notifications());
            try {
                SETTINGS_REPOSITORY.save(effective);
                SCRIPT_REPOSITORY.save(records);
                lastError = "";
            } catch (DataStoreException e) {
                lastError = e.getMessage();
                LOG.log(Level.SEVERE, "No se pudo guardar la configuración", e);
                throw e;
            }
        }
    }

    private static void makeExecutable(Path path) {
        try {
            Files.setPosixFilePermissions(path, EnumSet.of(
                    PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE,
                    PosixFilePermission.OWNER_EXECUTE));
        } catch (UnsupportedOperationException ignored) {
            // Non-POSIX file systems use their own permission model.
        } catch (IOException e) {
            LOG.log(Level.WARNING, "No se pudieron ajustar los permisos de " + path, e);
        }
    }
}
