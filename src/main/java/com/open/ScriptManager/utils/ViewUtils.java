package com.open.ScriptManager.utils;

import javafx.fxml.FXMLLoader;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.layout.Region;

import java.io.IOException;

public class ViewUtils {


    public static <T> FXMLLoader configurarDialogo(Dialog<T> dialog, String fxmlPath, String titulo) throws IOException {

        dialog.setTitle(titulo);


        if (ConfigManager.modoOscuro) {
            dialog.getDialogPane().getStylesheets().add(ViewUtils.class.getResource("/com/open/ScriptManager/css/styles.css").toExternalForm());
            dialog.getDialogPane().getStyleClass().add("dark-mode");
        }


        FXMLLoader loader = new FXMLLoader(ViewUtils.class.getResource(fxmlPath));
        Region layout = loader.load();


        dialog.getDialogPane().setContent(layout);
        //dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        return loader;
    }
}