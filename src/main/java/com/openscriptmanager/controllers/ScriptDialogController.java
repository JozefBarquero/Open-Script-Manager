package com.openscriptmanager.controllers;

import com.openscriptmanager.AppContext;
import com.openscriptmanager.config.AppLog;
import com.openscriptmanager.i18n.I18n;
import com.openscriptmanager.models.Script;
import com.openscriptmanager.ui.UiErrors;
import com.openscriptmanager.utils.ConfigManager;
import com.openscriptmanager.utils.SimpleIconsAPI;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

public class ScriptDialogController {

    private static final Logger LOG = AppLog.get(ScriptDialogController.class);

    @FXML private TextField txtTitulo;
    @FXML private javafx.scene.control.TextArea txtDesc;
    @FXML private TextField txtTimeout;
    @FXML private TextField txtWorkingDir;
    @FXML private TextField txtArgumentos;
    @FXML private TextField txtSchedule;
    @FXML private javafx.scene.control.TextArea txtEnv;
    @FXML private Label lblArchivo;
    @FXML private CheckBox chkAutoInicio;
    @FXML private CheckBox chkRestart;
    @FXML private javafx.scene.layout.FlowPane boxEtiquetas;
    @FXML private TextField txtNuevaEtiqueta;
    @FXML private javafx.scene.layout.VBox boxExportar;
    @FXML private javafx.scene.layout.VBox dangerZone;

    @FXML private javafx.scene.layout.VBox boxIconos;
    @FXML private TextField txtBuscarIcono;
    @FXML private ListView<String> listaResultadosIconos;
    @FXML private Label lblIconoSeleccionado;

    private String slugIconoSeleccionado = "";
    private volatile List<String> todosLosIconosCache = new ArrayList<>();

    private Script scriptExistente;
    private File archivoSeleccionado = null;
    private MainController mainController;
    private Button btnGuardar;
    private final Map<String, CheckBox> mapCheckboxes = new HashMap<>();
    private final AppContext context;

    public ScriptDialogController(AppContext context) {
        this.context = context;
    }

    public void initData(Script script, MainController mainController, Dialog<Script> dialog, ButtonType btnGuardarType) {
        this.scriptExistente = script;
        this.mainController = mainController;
        this.btnGuardar = (Button) dialog.getDialogPane().lookupButton(btnGuardarType);

        txtTitulo.textProperty().addListener((observable, oldValue, newValue) -> validarFormulario());
        txtDesc.textProperty().addListener((observable, oldValue, newValue) -> validarFormulario());

        cargarEtiquetas();

        if (scriptExistente != null) {
            txtTitulo.setText(scriptExistente.getTitulo());
            txtDesc.setText(scriptExistente.getDescripcion());
            txtTimeout.setText(String.valueOf(scriptExistente.getTimeoutSeconds()));
            txtWorkingDir.setText(scriptExistente.getWorkingDirectory());
            txtArgumentos.setText(String.join(" ", scriptExistente.getArgumentos()));
            txtSchedule.setText(String.valueOf(scriptExistente.getScheduleMinutes()));
            txtEnv.setText(scriptExistente.getEntorno().entrySet().stream()
                    .map(entry -> entry.getKey() + "=" + entry.getValue())
                    .collect(java.util.stream.Collectors.joining("\n")));
            lblArchivo.setText(fileName(scriptExistente.getComando()));
            chkAutoInicio.setSelected(scriptExistente.isAutoInicio());
            chkRestart.setSelected(scriptExistente.isRestartOnFailure());

            boxExportar.setVisible(true);
            boxExportar.setManaged(true);
            dangerZone.setVisible(true);
            dangerZone.setManaged(true);
        }

        validarFormulario();

        if (scriptExistente != null && scriptExistente.getIcono() != null) {
            slugIconoSeleccionado = scriptExistente.getIcono();
            lblIconoSeleccionado.setText(I18n.t("dialog.iconSelected", slugIconoSeleccionado));
        }

        if (ConfigManager.usarSimpleIcons) {
            boxIconos.setVisible(true);
            boxIconos.setManaged(true);

            Thread.startVirtualThread(() -> {
                List<String> names = SimpleIconsAPI.obtenerNombresIconos();
                Platform.runLater(() -> todosLosIconosCache = names);
            });

            txtBuscarIcono.textProperty().addListener((observable, oldValue, newValue) -> {
                listaResultadosIconos.getItems().clear();
                if (newValue != null && newValue.length() >= 2) {
                    String search = newValue.toLowerCase(java.util.Locale.ROOT);
                    for (String iconName : todosLosIconosCache) {
                        if (iconName.toLowerCase(java.util.Locale.ROOT).contains(search)) {
                            listaResultadosIconos.getItems().add(iconName);
                        }
                    }
                }
            });

            listaResultadosIconos.getSelectionModel().selectedItemProperty().addListener((observable, oldValue, newValue) -> {
                if (newValue != null) {
                    slugIconoSeleccionado = newValue;
                    lblIconoSeleccionado.setText(I18n.t("dialog.iconSelected", slugIconoSeleccionado));
                }
            });
        }
    }

    private void cargarEtiquetas() {
        for (String tag : mainController.getTags()) {
            CheckBox checkBox = new CheckBox(tag);
            checkBox.getStyleClass().add("label-standard");
            if (scriptExistente != null && scriptExistente.getEtiquetas().contains(tag)) {
                checkBox.setSelected(true);
            }
            mapCheckboxes.put(tag, checkBox);
            boxEtiquetas.getChildren().add(checkBox);
        }
    }

    @FXML
    private void seleccionarArchivo() {
        FileChooser chooser = new FileChooser();
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(I18n.t("dialog.scriptsFilter"), "*.sh", "*.py"));
        File file = chooser.showOpenDialog(txtTitulo.getScene().getWindow());
        if (file != null) {
            archivoSeleccionado = file;
            lblArchivo.setText(file.getName());
            validarFormulario();
        }
        if (archivoSeleccionado != null && ConfigManager.usarSimpleIcons) {
            String suggestion = SimpleIconsAPI.analizarScriptParaIcono(archivoSeleccionado);
            if (suggestion != null) {
                slugIconoSeleccionado = suggestion;
                lblIconoSeleccionado.setText(I18n.t("dialog.iconAuto", slugIconoSeleccionado));
            }
        }
    }

    @FXML
    private void agregarEtiqueta() {
        String tag = txtNuevaEtiqueta.getText().trim();
        if (!tag.isEmpty() && !mapCheckboxes.containsKey(tag)) {
            CheckBox checkBox = new CheckBox(tag);
            checkBox.getStyleClass().add("label-standard");
            checkBox.setSelected(true);
            mapCheckboxes.put(tag, checkBox);
            boxEtiquetas.getChildren().add(checkBox);
            txtNuevaEtiqueta.clear();
        }
    }

    @FXML
    private void exportarScript() {
        if (scriptExistente == null) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle(I18n.t("dialog.exportCopy"));
        chooser.setInitialFileName(fileName(scriptExistente.getComando()));
        File destination = chooser.showSaveDialog(txtTitulo.getScene().getWindow());
        if (destination == null) {
            return;
        }
        try {
            Files.copy(Paths.get(scriptExistente.getComando()), destination.toPath(), StandardCopyOption.REPLACE_EXISTING);
            UiErrors.showInfo(window(), I18n.t("settings.copyDone"),
                    I18n.t("settings.copyDoneMsg", destination.getAbsolutePath()));
        } catch (IOException e) {
            LOG.log(Level.SEVERE, "No se pudo exportar el script", e);
            UiErrors.show(window(), I18n.t("error.exportCopy"), e.getMessage(), e);
        }
    }

    @FXML
    private void eliminarScript() {
        if (scriptExistente == null) {
            return;
        }
        boolean confirmed = UiErrors.confirm(window(), I18n.t("settings.confirmDelete"),
                I18n.t("settings.deleteConfirmMsg"));
        if (!confirmed) {
            return;
        }
        mainController.eliminarScript(scriptExistente);
        Stage stage = (Stage) txtTitulo.getScene().getWindow();
        stage.close();
    }

    private void validarFormulario() {
        boolean valid = !txtTitulo.getText().trim().isEmpty()
                && !txtDesc.getText().trim().isEmpty()
                && (archivoSeleccionado != null || scriptExistente != null);
        if (btnGuardar != null) {
            btnGuardar.setDisable(!valid);
        }
    }

    public Script obtenerScriptResultante() {
        String command;
        if (archivoSeleccionado != null) {
            try {
                command = Path.of(ConfigManager.getScriptsDir(), ConfigManager.copiarScript(archivoSeleccionado)).toString();
            } catch (Exception e) {
                LOG.log(Level.SEVERE, "No se pudo copiar el script seleccionado", e);
                UiErrors.show(window(), I18n.t("error.copyScript"), e.getMessage(), e);
                return null;
            }
        } else if (scriptExistente != null) {
            command = scriptExistente.getComando();
        } else {
            return null;
        }

        Script script = scriptExistente != null ? scriptExistente : new Script(txtTitulo.getText(), txtDesc.getText(), command);
        script.tituloProperty().set(txtTitulo.getText());
        script.descripcionProperty().set(txtDesc.getText());
        if (archivoSeleccionado != null) {
            script.comandoProperty().set(command);
        }

        script.setAutoInicio(chkAutoInicio.isSelected());
        script.setRestartOnFailure(chkRestart.isSelected());
        script.setTimeoutSeconds(parseTimeout());
        script.setScheduleMinutes(parseSchedule());
        script.setWorkingDirectory(txtWorkingDir.getText().trim());
        script.getArgumentos().setAll(parseArguments());
        script.getEntorno().clear();
        script.getEntorno().putAll(parseEnvironment());
        script.getEtiquetas().clear();
        for (Map.Entry<String, CheckBox> entry : mapCheckboxes.entrySet()) {
            if (entry.getValue().isSelected()) {
                script.getEtiquetas().add(entry.getKey());
            }
        }
        script.setIcono(slugIconoSeleccionado);
        return script;
    }

    private String fileName(String command) {
        if (command == null || command.isBlank()) {
            return I18n.t("dialog.noFile");
        }
        Path path = Path.of(command);
        return path.getFileName() == null ? command : path.getFileName().toString();
    }

    private int parseTimeout() {
        try {
            return Math.max(0, Integer.parseInt(txtTimeout.getText().trim()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private int parseSchedule() {
        try {
            return Math.max(0, Integer.parseInt(txtSchedule.getText().trim()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private Map<String, String> parseEnvironment() {
        Map<String, String> environment = new LinkedHashMap<>();
        for (String line : txtEnv.getText().split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            int separator = trimmed.indexOf('=');
            if (separator <= 0) {
                continue;
            }
            String key = trimmed.substring(0, separator).trim();
            String value = trimmed.substring(separator + 1);
            if (key.matches("[A-Za-z_][A-Za-z0-9_]*")) {
                environment.put(key, value);
            }
        }
        return environment;
    }

    private List<String> parseArguments() {
        String text = txtArgumentos.getText().trim();
        if (text.isEmpty()) {
            return List.of();
        }
        return List.of(text.split("\\s+"));
    }

    private javafx.stage.Window window() {
        return txtTitulo.getScene() == null ? null : txtTitulo.getScene().getWindow();
    }
}
