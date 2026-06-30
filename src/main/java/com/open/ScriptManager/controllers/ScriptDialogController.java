package com.open.ScriptManager.controllers;

import com.open.ScriptManager.models.Script;
import com.open.ScriptManager.utils.ConfigManager;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;

public class ScriptDialogController {

    @FXML private TextField txtTitulo;
    @FXML private TextField txtDesc;
    @FXML private Label lblArchivo;
    @FXML private CheckBox chkAutoInicio;
    @FXML private FlowPane boxEtiquetas;
    @FXML private TextField txtNuevaEtiqueta;
    @FXML private VBox boxExportar;
    @FXML private VBox dangerZone;

    @FXML private VBox boxIconos;
    @FXML private TextField txtBuscarIcono;
    @FXML private ListView<String> listaResultadosIconos;
    @FXML private Label lblIconoSeleccionado;

    private String slugIconoSeleccionado = "";
    private java.util.List<String> todosLosIconosCache = new java.util.ArrayList<>();

    private Script scriptExistente;
    private File archivoSeleccionado = null;
    private MainController mainController;
    private Button btnGuardar;
    private Map<String, CheckBox> mapCheckboxes = new HashMap<>();

    public void initData(Script script, MainController mainController, Dialog<Script> dialog, ButtonType btnGuardarType) {
        this.scriptExistente = script;
        this.mainController = mainController;
        this.btnGuardar = (Button) dialog.getDialogPane().lookupButton(btnGuardarType);

        txtTitulo.textProperty().addListener((obs, old, newVal) -> validarFormulario());
        txtDesc.textProperty().addListener((obs, old, newVal) -> validarFormulario());

        cargarEtiquetas();

        if (scriptExistente != null) {
            txtTitulo.setText(scriptExistente.getTitulo());
            txtDesc.setText(scriptExistente.getDescripcion());
            lblArchivo.setText(Paths.get(scriptExistente.getComando()).getFileName().toString());
            chkAutoInicio.setSelected(scriptExistente.isAutoInicio());

            boxExportar.setVisible(true);
            boxExportar.setManaged(true);
            dangerZone.setVisible(true);
            dangerZone.setManaged(true);
        }

        validarFormulario();

        if (ConfigManager.usarSimpleIcons) {
            boxIconos.setVisible(true);
            boxIconos.setManaged(true);

            if (scriptExistente != null && scriptExistente.getIcono() != null) {
                slugIconoSeleccionado = scriptExistente.getIcono();
                lblIconoSeleccionado.setText("Icono seleccionado: " + slugIconoSeleccionado);
            }

            new Thread(() -> {
                todosLosIconosCache = com.open.ScriptManager.utils.SimpleIconsAPI.obtenerNombresIconos();
            }).start();

            txtBuscarIcono.textProperty().addListener((obs, oldVal, newVal) -> {
                listaResultadosIconos.getItems().clear();
                if (newVal != null && newVal.length() >= 2) {
                    for (String iconName : todosLosIconosCache) {
                        if (iconName.toLowerCase().contains(newVal.toLowerCase())) {
                            listaResultadosIconos.getItems().add(iconName);
                        }
                    }
                }
            });

            listaResultadosIconos.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
                if (newVal != null) {
                    slugIconoSeleccionado = newVal;
                    lblIconoSeleccionado.setText("Icono seleccionado: " + slugIconoSeleccionado);
                }
            });
        }
    }

    private void cargarEtiquetas() {
        for (String tag : mainController.getTodasLasEtiquetasGlobales()) {
            CheckBox cb = new CheckBox(tag);
            cb.getStyleClass().add("label-standard");
            if (scriptExistente != null && scriptExistente.getEtiquetas().contains(tag)) cb.setSelected(true);
            mapCheckboxes.put(tag, cb);
            boxEtiquetas.getChildren().add(cb);
        }
    }

    @FXML
    private void seleccionarArchivo() {
        FileChooser fc = new FileChooser();
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Scripts", "*.sh", "*.py"));
        File f = fc.showOpenDialog(txtTitulo.getScene().getWindow());
        if (f != null) {
            archivoSeleccionado = f;
            lblArchivo.setText(f.getName());
            validarFormulario();
        }
        if (archivoSeleccionado != null && ConfigManager.usarSimpleIcons) {
            String sugerencia = com.open.ScriptManager.utils.SimpleIconsAPI.analizarScriptParaIcono(archivoSeleccionado);
            if (sugerencia != null) {
                slugIconoSeleccionado = sugerencia;
                lblIconoSeleccionado.setText("Icono automático asignado: " + slugIconoSeleccionado);
            }
        }
    }

    @FXML
    private void agregarEtiqueta() {
        String nTag = txtNuevaEtiqueta.getText().trim();
        if (!nTag.isEmpty() && !mapCheckboxes.containsKey(nTag)) {
            CheckBox cb = new CheckBox(nTag);
            cb.getStyleClass().add("label-standard");
            cb.setSelected(true);
            mapCheckboxes.put(nTag, cb);
            boxEtiquetas.getChildren().add(cb);
            txtNuevaEtiqueta.clear();
        }
    }

    @FXML
    private void exportarScript() {
        if (scriptExistente == null) return;
        FileChooser fc = new FileChooser();
        fc.setTitle("Guardar Copia del Script");
        fc.setInitialFileName(Paths.get(scriptExistente.getComando()).getFileName().toString());
        File dest = fc.showSaveDialog(txtTitulo.getScene().getWindow());
        if(dest != null) {
            try {
                Files.copy(Paths.get(scriptExistente.getComando()), dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
                new Alert(Alert.AlertType.INFORMATION, "Copia guardada exitosamente.").show();
            } catch (IOException ex) {
                ex.printStackTrace();
            }
        }
    }

    @FXML
    private void eliminarScript() {
        if (scriptExistente == null) return;
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "¿Estás totalmente seguro de que quieres eliminar este script? Esta acción no se puede deshacer.", ButtonType.YES, ButtonType.NO);
        confirm.setHeaderText("Confirmar Borrado");

        if (ConfigManager.modoOscuro) {
            confirm.getDialogPane().getStylesheets().add(getClass().getResource("/com/open/ScriptManager/css/styles.css").toExternalForm());
            confirm.getDialogPane().getStyleClass().add("dark-mode");
        }

        confirm.showAndWait().ifPresent(res -> {
            if(res == ButtonType.YES) {
                mainController.eliminarScript(scriptExistente);
                Stage stage = (Stage) txtTitulo.getScene().getWindow();
                stage.close();
            }
        });
    }

    private void validarFormulario() {
        boolean isValid = !txtTitulo.getText().trim().isEmpty() &&
                !txtDesc.getText().trim().isEmpty() &&
                (archivoSeleccionado != null || scriptExistente != null);
        if (btnGuardar != null) btnGuardar.setDisable(!isValid);
    }

    public Script obtenerScriptResultante() {
        String comando = "";
        if (archivoSeleccionado != null) {
            try {
                String nombreCopiado = ConfigManager.copiarScript(archivoSeleccionado);
                comando = ConfigManager.getScriptsDir() + File.separator + nombreCopiado;
            } catch (Exception ex) {
                ex.printStackTrace();
                return null;
            }
        } else if (scriptExistente != null) {
            comando = scriptExistente.getComando();
        }

        Script s = scriptExistente != null ? scriptExistente : new Script(txtTitulo.getText(), txtDesc.getText(), comando);
        if (scriptExistente != null) {
            s.tituloProperty().set(txtTitulo.getText());
            s.descripcionProperty().set(txtDesc.getText());
            if (archivoSeleccionado != null) s.comandoProperty().set(comando);
        }

        s.setAutoInicio(chkAutoInicio.isSelected());
        s.getEtiquetas().clear();

        for (Map.Entry<String, CheckBox> entry : mapCheckboxes.entrySet()) {
            if (entry.getValue().isSelected()) s.getEtiquetas().add(entry.getKey());
            if (entry.getValue().isSelected() && !mainController.getTodasLasEtiquetasGlobales().contains(entry.getKey())) {
                mainController.getTodasLasEtiquetasGlobales().add(entry.getKey());
            }
        }

        s.setIcono(slugIconoSeleccionado);
        return s;
    }
}