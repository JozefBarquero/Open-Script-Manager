package com.open.ScriptManager.controllers;

import com.open.ScriptManager.utils.ConfigManager;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.CheckBox;

import java.io.File;

import com.open.ScriptManager.utils.AbrirEnNavegador;


public class SettingsController {

    @FXML private CheckBox chkMinimizarBandeja;
    @FXML private CheckBox chkUsarSimpleIcons;

    @FXML
    public void initialize() {
        chkMinimizarBandeja.setSelected(ConfigManager.minimizarBandeja);
        chkUsarSimpleIcons.setSelected(ConfigManager.usarSimpleIcons);

        chkMinimizarBandeja.setOnAction(e -> {
            ConfigManager.minimizarBandeja = chkMinimizarBandeja.isSelected();
        });

        chkUsarSimpleIcons.setOnAction(e -> {
            ConfigManager.usarSimpleIcons = chkUsarSimpleIcons.isSelected();
        });
    }

    @FXML
    private void abrirDisclaimer() {
        AbrirEnNavegador.openURL("https://github.com/simple-icons/simple-icons/blob/develop/DISCLAIMER.md");
    }

    @FXML
    private void borrarCache() {
        File dir = new File(ConfigManager.CACHE_DIR);
        if (dir.exists()) {
            for (File file : dir.listFiles()) {
                file.delete();
            }
        }
        Alert alert = new Alert(Alert.AlertType.INFORMATION, "La caché de iconos ha sido borrada.");
        alert.showAndWait();
    }
}