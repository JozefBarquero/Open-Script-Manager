package com.openscriptmanager.controllers;

import com.openscriptmanager.BuildInfo;
import com.openscriptmanager.config.AppLog;
import com.openscriptmanager.i18n.I18n;
import com.openscriptmanager.platform.BrowserService;
import com.openscriptmanager.ui.UiErrors;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.Label;

import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;

public class AboutController {

    private static final Logger LOG = AppLog.get(AboutController.class);

    @FXML private Label lblVersion;

    @FXML
    public void initialize() {
        if (lblVersion != null) {
            lblVersion.setText(I18n.t("about.version", BuildInfo.version()));
        }
    }

    @FXML
    void abrirRepositorioProyecto(ActionEvent event) {
        open("https://github.com/JozefBarquero/Open-Script-Manager");
    }

    @FXML
    void abrirSimpleIcons(ActionEvent event) {
        open("https://github.com/simple-icons/simple-icons");
    }

    public void abrirMaterialDesign(ActionEvent actionEvent) {
        open("https://github.com/google/material-design-icons");
    }

    public void abrirJavaFX(ActionEvent actionEvent) {
        open("https://openjfx.io/");
    }

    private void open(String url) {
        try {
            BrowserService.open(url);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "No se pudo abrir " + url, e);
            UiErrors.show(null, I18n.t("error.openLink"), url, e);
        }
    }
}
