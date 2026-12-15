package com.openscriptmanager.controllers;

import com.openscriptmanager.AppContext;
import com.openscriptmanager.config.AppLog;
import com.openscriptmanager.i18n.I18n;
import com.openscriptmanager.models.Script;
import com.openscriptmanager.runtime.ScriptRuntimeService;
import com.openscriptmanager.ui.DialogService;
import com.openscriptmanager.ui.UiErrors;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

import java.io.IOException;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

public class ScriptCardController {

    private static final Logger LOG = AppLog.get(ScriptCardController.class);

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
    private final AppContext context;

    public ScriptCardController(AppContext context) {
        this.context = context;
    }

    public void initData(Script script, MainController mainController) {
        this.script = script;
        this.mainController = mainController;

        lblTitulo.textProperty().bind(script.tituloProperty());
        lblDesc.textProperty().bind(script.descripcionProperty());

        // VBox sizes wrapping labels with their unconstrained pref height; recalculate
        // it when the card gets its real width so long descriptions are never clipped.
        lblDesc.widthProperty().addListener((observable, oldWidth, newWidth) -> {
            if (newWidth.doubleValue() > 0) {
                double requiredHeight = lblDesc.prefHeight(newWidth.doubleValue());
                if (Math.abs(lblDesc.getPrefHeight() - requiredHeight) > 0.5) {
                    lblDesc.setPrefHeight(requiredHeight);
                    lblDesc.requestLayout();
                }
            }
        });

        actualizarVistaFavorito();
        actualizarVistaEjecucion(script.isEnEjecucion());

        script.enEjecucionProperty().addListener((observable, oldValue, newValue) -> actualizarVistaEjecucion(newValue));
        script.favoritoProperty().addListener((observable, oldValue, newValue) -> actualizarVistaFavorito());

        script.iconoProperty().addListener((observable, oldValue, newValue) -> cargarIcono());
        cargarIcono();
    }

    private void actualizarVistaFavorito() {
        btnFav.setOpacity(script.isFavorito() ? 1.0 : 0.3);
    }

    private void actualizarVistaEjecucion(boolean enEjecucion) {
        btnTerminal.setDisable(false);
        if (enEjecucion) {
            lblEstadoActual.setText(I18n.t("card.on"));
            circuloEstado.setFill(Color.web("#34c759"));
            btnAccion.setText(I18n.t("card.stop"));
            btnAccion.setAccessibleText(I18n.t("card.accessible.stop"));
            setButtonImage("/com/openscriptmanager/images/stop.png");
            btnAccion.getStyleClass().setAll("button", "btn-danger");
        } else {
            lblEstadoActual.setText(I18n.t("card.off"));
            circuloEstado.setFill(Color.web("#ff3b30"));
            btnAccion.setText(I18n.t("card.start"));
            btnAccion.setAccessibleText(I18n.t("card.accessible.start"));
            setButtonImage("/com/openscriptmanager/images/play_arrow.png");
            btnAccion.getStyleClass().setAll("button", "btn-primary");
        }
    }

    private void setButtonImage(String resource) {
        try {
            String url = Objects.requireNonNull(getClass().getResource(resource)).toExternalForm();
            imgPlayStop.setImage(new Image(url));
        } catch (NullPointerException e) {
            LOG.log(Level.WARNING, "No se encontró la imagen " + resource, e);
        }
    }

    private void cargarIcono() {
        if (!com.openscriptmanager.utils.ConfigManager.usarSimpleIcons
                || script.getIcono() == null || script.getIcono().isBlank()) {
            svgIcono.setVisible(false);
            svgIcono.setManaged(false);
            return;
        }
        String slug = script.getIcono();
        Thread.startVirtualThread(() -> {
            String path = com.openscriptmanager.utils.SimpleIconsAPI.getSvgPath(slug);
            if (path != null) {
                Platform.runLater(() -> {
                    svgIcono.setContent(path);
                    svgIcono.setVisible(true);
                    svgIcono.setManaged(true);
                });
            }
        });
    }

    @FXML
    private void toggleFavorito() {
        script.setFavorito(!script.isFavorito());
    }

    @FXML
    private void abrirLogs() {
        try {
            DialogService.LoadedWindow window = DialogService.loadWindow(context, ventana(),
                    I18n.t("logWindow.title", script.getTitulo()), "/com/openscriptmanager/views/LogViewer.fxml");
            LogViewerController controller = window.loader().getController();
            controller.initData(script);
            window.stage().show();
        } catch (IOException e) {
            LOG.log(Level.SEVERE, "No se pudo abrir el visor de logs", e);
            UiErrors.show(ventana(), I18n.t("error.openLogs"), e.getMessage(), e);
        }
    }

    @FXML
    private void editarScript(javafx.event.ActionEvent event) {
        mainController.mostrarDialogoScript(script, event);
    }

    @FXML
    private void toggleEjecucion() {
        if (context.runtime().isRunning(script.getId())) {
            context.runtime().stop(script);
            return;
        }
        ScriptRuntimeService.StartResult result = context.runtime().start(script);
        if (result.status() == ScriptRuntimeService.Status.FAILED) {
            UiErrors.show(ventana(), I18n.t("error.startScript"), result.message());
        }
    }

    private javafx.stage.Window ventana() {
        return btnAccion.getScene() == null ? null : btnAccion.getScene().getWindow();
    }
}
