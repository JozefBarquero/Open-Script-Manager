package com.openscriptmanager.ui;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.TextArea;
import javafx.stage.Window;

import java.io.PrintWriter;
import java.io.StringWriter;

public final class UiErrors {

    private UiErrors() {
    }

    public static void show(Window owner, String header, String message, Throwable error) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        if (owner != null) {
            alert.initOwner(owner);
        }
        alert.setTitle("Open Script Manager");
        alert.setHeaderText(header);
        alert.setContentText(message);
        if (error != null) {
            TextArea details = new TextArea(stackTrace(error));
            details.setEditable(false);
            details.setWrapText(false);
            details.setPrefRowCount(12);
            alert.getDialogPane().setExpandableContent(details);
        }
        ThemeManager.apply(alert.getDialogPane());
        alert.showAndWait();
    }

    public static void show(Window owner, String header, String message) {
        show(owner, header, message, null);
    }

    public static void showInfo(Window owner, String header, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        if (owner != null) {
            alert.initOwner(owner);
        }
        alert.setTitle("Open Script Manager");
        alert.setHeaderText(header);
        alert.setContentText(message);
        ThemeManager.apply(alert.getDialogPane());
        alert.showAndWait();
    }

    public static boolean confirm(Window owner, String header, String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.YES, ButtonType.NO);
        if (owner != null) {
            alert.initOwner(owner);
        }
        alert.setTitle("Open Script Manager");
        alert.setHeaderText(header);
        ThemeManager.apply(alert.getDialogPane());
        return alert.showAndWait().filter(ButtonType.YES::equals).isPresent();
    }

    private static String stackTrace(Throwable error) {
        StringWriter writer = new StringWriter();
        error.printStackTrace(new PrintWriter(writer));
        return writer.toString();
    }
}
