package com.openscriptmanager.ui;

import com.openscriptmanager.config.AppLog;
import com.openscriptmanager.utils.ConfigManager;
import javafx.scene.Parent;
import javafx.scene.control.DialogPane;

import java.net.URL;
import java.util.logging.Logger;

public final class ThemeManager {

    private static final Logger LOG = AppLog.get(ThemeManager.class);
    private static final String STYLESHEET = "/com/openscriptmanager/css/styles.css";

    private ThemeManager() {
    }

    public static void apply(Parent root) {
        String stylesheet = stylesheetUrl();
        if (stylesheet != null && !root.getStylesheets().contains(stylesheet)) {
            root.getStylesheets().add(stylesheet);
        }
        applyDarkClass(root);
    }

    public static void apply(DialogPane pane) {
        String stylesheet = stylesheetUrl();
        if (stylesheet != null && !pane.getStylesheets().contains(stylesheet)) {
            pane.getStylesheets().add(stylesheet);
        }
        applyDarkClass(pane);
    }

    private static void applyDarkClass(javafx.scene.Node node) {
        if (ConfigManager.modoOscuro) {
            if (!node.getStyleClass().contains("dark-mode")) {
                node.getStyleClass().add("dark-mode");
            }
        } else {
            node.getStyleClass().remove("dark-mode");
        }
    }

    private static String stylesheetUrl() {
        URL resource = ThemeManager.class.getResource(STYLESHEET);
        if (resource == null) {
            LOG.warning("No se encontró la hoja de estilos " + STYLESHEET);
            return null;
        }
        return resource.toExternalForm();
    }
}
