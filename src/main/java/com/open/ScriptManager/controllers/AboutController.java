package com.open.ScriptManager.controllers;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import com.open.ScriptManager.utils.AbrirEnNavegador;

public class AboutController {

    @FXML
    void abrirRepositorioProyecto(ActionEvent event) {
        AbrirEnNavegador.openURL("https://github.com/JozefBarquero/Open-Script-Manager");
    }

    @FXML
    void abrirSimpleIcons(ActionEvent event) {
        AbrirEnNavegador.openURL("https://github.com/simple-icons/simple-icons");
    }

    public void abrirMaterialDesign(ActionEvent actionEvent) {
        AbrirEnNavegador.openURL("https://github.com/google/material-design-icons");
    }

    public void abrirJavaFX(ActionEvent actionEvent) {
        AbrirEnNavegador.openURL("https://openjfx.io/");
    }
}