package com.openscriptmanager.controllers;

import com.openscriptmanager.AppContext;
import com.openscriptmanager.config.AppLog;
import com.openscriptmanager.i18n.I18n;
import com.openscriptmanager.models.Script;
import com.openscriptmanager.ui.UiErrors;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

public class LogViewerController {

    private static final Logger LOG = AppLog.get(LogViewerController.class);

    @FXML private Label lblTitle;
    @FXML private TextArea txtLog;
    @FXML private Button btnCopiar;

    private Script script;
    private Timeline refresh;
    private PauseTransition copyFeedback;
    private final AppContext context;

    public LogViewerController(AppContext context) {
        this.context = context;
    }

    @FXML
    private void initialize() {
        btnCopiar.disableProperty().bind(Bindings.isEmpty(txtLog.textProperty()));
        btnCopiar.setTooltip(new Tooltip(I18n.t("log.copyTooltip")));
    }

    public void initData(Script script) {
        this.script = script;
        lblTitle.setText(I18n.t("log.title", script.getTitulo()));
        refrescar();
        refresh = new Timeline(new KeyFrame(Duration.seconds(1), event -> refrescar()));
        refresh.setCycleCount(Timeline.INDEFINITE);
        refresh.play();
        if (txtLog.getScene() != null && txtLog.getScene().getWindow() instanceof Stage stage) {
            stage.setOnCloseRequest(event -> {
                if (refresh != null) {
                    refresh.stop();
                }
            });
        }
    }

    @FXML
    private void refrescar() {
        if (script == null) {
            return;
        }
        List<String> lines = context.runtime().logs().tailLatest(script.getId(), 1000);
        String text = String.join("\n", lines);
        if (!text.equals(txtLog.getText())) {
            txtLog.setText(text);
            txtLog.positionCaret(text.length());
        }
    }

    @FXML
    private void abrirTerminal() {
        Path logFile = context.runtime().logs().latestLog(script.getId());
        try {
            context.terminal().openLog(logFile);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "No se pudo abrir la terminal", e);
            UiErrors.show(txtLog.getScene().getWindow(), I18n.t("error.openTerminal"), e.getMessage());
        }
    }

    @FXML
    private void copiarLogs() {
        String text = txtLog.getText();
        if (text == null || text.isEmpty()) {
            return;
        }
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);

        if (copyFeedback != null) {
            copyFeedback.stop();
        }
        btnCopiar.setText(I18n.t("log.copied"));
        copyFeedback = new PauseTransition(Duration.seconds(2));
        copyFeedback.setOnFinished(event -> btnCopiar.setText(I18n.t("log.copy")));
        copyFeedback.play();
    }

    @FXML
    private void cerrar() {
        if (refresh != null) {
            refresh.stop();
        }
        if (copyFeedback != null) {
            copyFeedback.stop();
        }
        Stage stage = (Stage) txtLog.getScene().getWindow();
        stage.close();
    }
}
