package com.openscriptmanager.controllers;

import com.openscriptmanager.AppContext;
import com.openscriptmanager.api.AuditLog;
import com.openscriptmanager.config.ApiSettings;
import com.openscriptmanager.config.AppLog;
import com.openscriptmanager.config.AppPaths;
import com.openscriptmanager.i18n.I18n;
import com.openscriptmanager.platform.BrowserService;
import com.openscriptmanager.ui.UiErrors;
import com.openscriptmanager.persistence.ScriptRecord;
import com.openscriptmanager.utils.BackupService;
import com.openscriptmanager.utils.ConfigManager;
import javafx.animation.PauseTransition;
import javafx.fxml.FXML;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.stage.FileChooser;
import javafx.util.Duration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

public class SettingsController {

    private static final Logger LOG = AppLog.get(SettingsController.class);

    @FXML private CheckBox chkMinimizarBandeja;
    @FXML private CheckBox chkNotificaciones;
    @FXML private CheckBox chkUsarSimpleIcons;
    @FXML private CheckBox chkApiEnabled;
    @FXML private TextField txtApiPort;
    @FXML private Label lblApiUrl;
    @FXML private Label lblApiToken;
    @FXML private Label lblApiStatus;

    private Runnable onChange;
    private Consumer<List<ScriptRecord>> onImport;
    private PauseTransition clipboardClear;
    private final AppContext context;

    public SettingsController(AppContext context) {
        this.context = context;
    }

    public void initData(Runnable onChange, Consumer<List<ScriptRecord>> onImport) {
        this.onChange = onChange;
        this.onImport = onImport;
        actualizarEstadoApi();
    }

    @FXML
    public void initialize() {
        chkMinimizarBandeja.setSelected(ConfigManager.minimizarBandeja);
        chkNotificaciones.setSelected(ConfigManager.notificaciones);
        chkUsarSimpleIcons.setSelected(ConfigManager.usarSimpleIcons);
        chkApiEnabled.setSelected(ConfigManager.api.enabled());
        txtApiPort.setText(String.valueOf(ConfigManager.api.port()));

        chkMinimizarBandeja.setOnAction(event -> {
            ConfigManager.minimizarBandeja = chkMinimizarBandeja.isSelected();
            persist();
        });
        chkNotificaciones.setOnAction(event -> {
            ConfigManager.notificaciones = chkNotificaciones.isSelected();
            persist();
        });
        chkUsarSimpleIcons.setOnAction(event -> {
            ConfigManager.usarSimpleIcons = chkUsarSimpleIcons.isSelected();
            persist();
        });
        chkApiEnabled.setOnAction(event -> aplicarApi());
        txtApiPort.setOnAction(event -> aplicarApi());
        txtApiPort.focusedProperty().addListener((observable, wasFocused, isFocused) -> {
            if (!isFocused) {
                aplicarApi();
            }
        });
        actualizarEstadoApi();
    }

    private void aplicarApi() {
        int port;
        try {
            port = Integer.parseInt(txtApiPort.getText().trim());
        } catch (NumberFormatException e) {
            UiErrors.show(chkApiEnabled.getScene().getWindow(), I18n.t("error.port"),
                    I18n.t("error.portRange"));
            txtApiPort.setText(String.valueOf(ConfigManager.api.port()));
            return;
        }
        if (port < 1024 || port > 65_535) {
            UiErrors.show(chkApiEnabled.getScene().getWindow(), I18n.t("error.port"),
                    I18n.t("error.portRange"));
            txtApiPort.setText(String.valueOf(ConfigManager.api.port()));
            return;
        }
        context.api().update(chkApiEnabled.isSelected(), port);
        persist();
        actualizarEstadoApi();
    }

    @FXML
    private void generarTokenApi() {
        String token = context.api().rotateToken();
        ClipboardContent content = new ClipboardContent();
        content.putString(token);
        Clipboard.getSystemClipboard().setContent(content);
        lblApiToken.setText(I18n.t("status.tokenCopiedNoValue"));
        if (clipboardClear != null) {
            clipboardClear.stop();
        }
        clipboardClear = new PauseTransition(Duration.seconds(60));
        clipboardClear.setOnFinished(event -> {
            Clipboard clipboard = Clipboard.getSystemClipboard();
            if (clipboard.hasString() && token.equals(clipboard.getString())) {
                clipboard.clear();
            }
        });
        clipboardClear.play();
        actualizarEstadoApi();
        persist();
    }

    @FXML
    private void copiarUrlApi() {
        ClipboardContent content = new ClipboardContent();
        content.putString(context.api().url());
        Clipboard.getSystemClipboard().setContent(content);
        actualizarEstadoApi();
    }

    @FXML
    private void exportarCopia() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(I18n.t("settings.exportChooser"));
        chooser.setInitialFileName("open-script-manager-backup.zip");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(I18n.t("settings.backupFilter"), "*.zip"));
        File destination = chooser.showSaveDialog(chkUsarSimpleIcons.getScene().getWindow());
        if (destination == null) {
            return;
        }
        try {
            BackupService.exportTo(destination.toPath());
            AuditLog.record("backup-export", "-", "UI", "OK");
            UiErrors.showInfo(chkUsarSimpleIcons.getScene().getWindow(), I18n.t("settings.exportDone"),
                    I18n.t("settings.exportDoneMsg", destination.getAbsolutePath()));
        } catch (IOException | RuntimeException e) {
            AuditLog.record("backup-export", "-", "UI", "FAILED");
            LOG.log(Level.SEVERE, "No se pudo exportar la copia", e);
            UiErrors.show(chkUsarSimpleIcons.getScene().getWindow(), I18n.t("error.exportBackup"), e.getMessage(), e);
        }
    }

    @FXML
    private void importarCopia() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(I18n.t("settings.importChooser"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(I18n.t("settings.backupFilter"), "*.zip"));
        File source = chooser.showOpenDialog(chkUsarSimpleIcons.getScene().getWindow());
        if (source == null) {
            return;
        }
        try {
            BackupService.ImportResult result = BackupService.readForImport(source.toPath());
            if (onImport != null) {
                onImport.accept(result.records());
            }
            AuditLog.record("backup-import", "-", "UI", "OK:" + result.records().size());
            String warnings = result.warnings().isEmpty() ? "" : "\n" + I18n.t("settings.importWarnings")
                    + "\n" + String.join("\n", result.warnings());
            UiErrors.showInfo(chkUsarSimpleIcons.getScene().getWindow(), I18n.t("settings.importDone"),
                    I18n.t("settings.importDoneMsg", result.records().size()) + warnings);
        } catch (IOException | RuntimeException e) {
            AuditLog.record("backup-import", "-", "UI", "FAILED");
            LOG.log(Level.SEVERE, "No se pudo importar la copia", e);
            UiErrors.show(chkUsarSimpleIcons.getScene().getWindow(), I18n.t("error.importBackup"), e.getMessage(), e);
        }
    }

    private void actualizarEstadoApi() {
        if (lblApiUrl != null) {
            lblApiUrl.setText(I18n.t("status.url", context.api().url()));
        }
        if (lblApiStatus != null) {
            ApiSettings settings = ConfigManager.api;
            if (!settings.enabled()) {
                lblApiStatus.setText(I18n.t("status.apiDisabled"));
            } else if (!settings.hasToken()) {
                lblApiStatus.setText(I18n.t("status.apiNoToken"));
            } else if (context.api().isRunning()) {
                lblApiStatus.setText(I18n.t("status.apiRunning"));
            } else {
                lblApiStatus.setText(I18n.t("status.apiError", context.api().lastError()));
            }
        }
    }

    private void persist() {
        if (onChange != null) {
            onChange.run();
        }
    }

    @FXML
    private void abrirDisclaimer() {
        try {
            BrowserService.open("https://github.com/simple-icons/simple-icons/blob/develop/DISCLAIMER.md");
        } catch (IOException e) {
            LOG.log(Level.WARNING, "No se pudo abrir el aviso de Simple Icons", e);
            UiErrors.show(chkUsarSimpleIcons.getScene().getWindow(), I18n.t("error.openLink"), e.getMessage(), e);
        }
    }

    @FXML
    private void borrarCache() {
        Path cache = AppPaths.cacheDir();
        AtomicInteger deleted = new AtomicInteger();
        try (Stream<Path> paths = Files.walk(cache)) {
            paths.sorted(Comparator.reverseOrder())
                    .filter(path -> !path.equals(cache))
                    .forEach(path -> {
                        try {
                            Files.deleteIfExists(path);
                            deleted.incrementAndGet();
                        } catch (IOException e) {
                            LOG.log(Level.WARNING, "No se pudo borrar " + path, e);
                        }
                    });
            UiErrors.showInfo(chkUsarSimpleIcons.getScene().getWindow(), I18n.t("settings.cacheDone"),
                    I18n.t("settings.cacheDoneMsg", deleted.get()));
        } catch (IOException e) {
            LOG.log(Level.SEVERE, "No se pudo recorrer la caché", e);
            UiErrors.show(chkUsarSimpleIcons.getScene().getWindow(), I18n.t("error.cache"), e.getMessage(), e);
        }
    }
}
