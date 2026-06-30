package com.open.ScriptManager.controllers;

import com.open.ScriptManager.models.Script;
import com.open.ScriptManager.models.Sesion;
import com.open.ScriptManager.utils.ScriptRunner;
import com.open.ScriptManager.utils.TerminalRunner;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

import java.util.Objects;

public class ScriptCardController {

    @FXML private Label lblTitulo;
    @FXML private Button btnFav;
    @FXML private Label lblDesc;
    @FXML private Label lblEstadoActual;
    @FXML private Circle circuloEstado;
    @FXML private Button btnTerminal;
    @FXML private Button btnEditar;
    @FXML private Button btnAccion;
    @FXML private ImageView imgPlayStop;
    @FXML private javafx.scene.shape.SVGPath svgIcono;

    private Script script;
    private MainController mainController;

    public void initData(Script script, MainController mainController) {
        this.script = script;
        this.mainController = mainController;

        lblTitulo.textProperty().bind(script.tituloProperty());
        lblDesc.textProperty().bind(script.descripcionProperty());

        actualizarVistaFavorito();
        actualizarVistaEjecucion(script.isEnEjecucion());

        script.enEjecucionProperty().addListener((obs, oldVal, newVal) -> actualizarVistaEjecucion(newVal));
        script.favoritoProperty().addListener((obs, oldVal, newVal) -> actualizarVistaFavorito());

        Runnable cargarIcono = () -> {
            if (com.open.ScriptManager.utils.ConfigManager.usarSimpleIcons
                    && script.getIcono() != null && !script.getIcono().isEmpty()) {

                new Thread(() -> {
                    String path = com.open.ScriptManager.utils.SimpleIconsAPI.getSvgPath(script.getIcono());
                    if (path != null) {
                        javafx.application.Platform.runLater(() -> {
                            svgIcono.setContent(path);
                            svgIcono.setVisible(true);
                            svgIcono.setManaged(true);
                        });
                    }
                }).start();
            } else {
                svgIcono.setVisible(false);
                svgIcono.setManaged(false);
            }
        };

        script.iconoProperty().addListener((obs, oldVal, newVal) -> cargarIcono.run());
        cargarIcono.run();
    }

    private void actualizarVistaFavorito() {
        btnFav.setOpacity(script.isFavorito() ? 1.0 : 0.3);
    }

    private void actualizarVistaEjecucion(boolean enEjecucion) {
        btnTerminal.setDisable(!enEjecucion);
        try {
            if (enEjecucion) {
                lblEstadoActual.setText("Ejecutando");
                circuloEstado.setFill(Color.web("#34c759"));
                btnAccion.setText("Detener");

                String rutaImg = Objects.requireNonNull(getClass().getResource("/com/open/ScriptManager/images/stop.png")).toExternalForm();
                imgPlayStop.setImage(new Image(rutaImg));

                btnAccion.getStyleClass().setAll("button", "btn-danger");
            } else {
                lblEstadoActual.setText("Apagado");
                circuloEstado.setFill(Color.web("#ff3b30"));
                btnAccion.setText("Iniciar");

                String rutaImg = Objects.requireNonNull(getClass().getResource("/com/open/ScriptManager/images/play_arrow.png")).toExternalForm();
                imgPlayStop.setImage(new Image(rutaImg));

                btnAccion.getStyleClass().setAll("button", "btn-primary");
            }
        } catch (NullPointerException e) {
            System.err.println("Error: No se pudo encontrar el archivo de imagen. Verifica la ruta en los recursos.");
        }
    }

    @FXML
    private void toggleFavorito() {
        script.setFavorito(!script.isFavorito());
    }

    @FXML
    private void abrirTerminal() {
        String logPath = script.getLogFilePath();
        String terminal = Sesion.getInstancia().getTerminal();
        if (logPath == null || logPath.isEmpty() || terminal == null || terminal.isEmpty()) return;

        String commandToTail = "tail -n +1 -f " + logPath;
        TerminalRunner runner = new TerminalRunner();
        String fullCommand = runner.getTerminalCommand(terminal, commandToTail);
        try { new ProcessBuilder("bash", "-c", fullCommand).start(); } catch (Exception ex) { ex.printStackTrace(); }
    }

    @FXML
    private void editarScript(javafx.event.ActionEvent event) {
        mainController.mostrarDialogoScript(script, event);
    }


    @FXML
    private void toggleEjecucion() {
        if (!script.isEnEjecucion()) {
            ScriptRunner.ejecutar(script);
        } else {
            Process process = script.getProcess();
            if (process != null) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
            }
        }
    }
}