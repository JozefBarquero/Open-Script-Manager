package com.openscriptmanager;

import com.openscriptmanager.api.ApiServerManager;
import com.openscriptmanager.config.AppPaths;
import com.openscriptmanager.controllers.AboutController;
import com.openscriptmanager.controllers.LogViewerController;
import com.openscriptmanager.controllers.MainController;
import com.openscriptmanager.controllers.ScriptCardController;
import com.openscriptmanager.controllers.ScriptDialogController;
import com.openscriptmanager.controllers.SettingsController;
import com.openscriptmanager.i18n.I18n;
import com.openscriptmanager.platform.TerminalService;
import com.openscriptmanager.runtime.InterpreterResolver;
import com.openscriptmanager.runtime.LogService;
import com.openscriptmanager.runtime.RunHistoryService;
import com.openscriptmanager.runtime.RunningProcessRegistry;
import com.openscriptmanager.runtime.SchedulerService;
import com.openscriptmanager.runtime.ScriptRegistry;
import com.openscriptmanager.runtime.ScriptRuntimeService;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;

import java.net.URL;

/**
 * Composition root. Builds and owns every service, and injects them into FXML
 * controllers so nothing relies on static singletons.
 */
public final class AppContext {

    private final ScriptRegistry registry;
    private final ScriptRuntimeService runtime;
    private final SchedulerService scheduler;
    private final TerminalService terminal;
    private final ApiServerManager api;

    public AppContext() {
        LogService logs = new LogService(AppPaths.logsDir());
        this.registry = new ScriptRegistry();
        this.runtime = new ScriptRuntimeService(
                logs,
                new InterpreterResolver(),
                new RunHistoryService(AppPaths.stateDir().resolve("runs.json")),
                Platform::runLater,
                new RunningProcessRegistry(AppPaths.stateDir().resolve("running.json")));
        this.scheduler = new SchedulerService(runtime);
        this.terminal = TerminalService.detectDefault();
        this.api = new ApiServerManager(runtime, registry);
    }

    public ScriptRegistry registry() {
        return registry;
    }

    public ScriptRuntimeService runtime() {
        return runtime;
    }

    public SchedulerService scheduler() {
        return scheduler;
    }

    public TerminalService terminal() {
        return terminal;
    }

    public ApiServerManager api() {
        return api;
    }

    public FXMLLoader loader(String fxmlPath) {
        URL resource = getClass().getResource(fxmlPath);
        if (resource == null) {
            throw new IllegalArgumentException("No se encontró la vista: " + fxmlPath);
        }
        FXMLLoader loader = new FXMLLoader(resource);
        loader.setResources(I18n.bundle());
        loader.setControllerFactory(this::createController);
        return loader;
    }

    public void shutdown() {
        scheduler.stop();
        api.stop();
        runtime.stopAll();
        terminal.closeAll();
    }

    private Object createController(Class<?> type) {
        if (type == MainController.class) {
            return new MainController(this);
        }
        if (type == ScriptCardController.class) {
            return new ScriptCardController(this);
        }
        if (type == ScriptDialogController.class) {
            return new ScriptDialogController(this);
        }
        if (type == SettingsController.class) {
            return new SettingsController(this);
        }
        if (type == LogViewerController.class) {
            return new LogViewerController(this);
        }
        if (type == AboutController.class) {
            return new AboutController();
        }
        try {
            return type.getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("No se pudo crear el controlador " + type.getName(), e);
        }
    }
}
