package com.openscriptmanager.ui;

import com.openscriptmanager.AppContext;
import com.openscriptmanager.config.AppLog;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Rectangle2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Dialog;
import javafx.scene.control.ScrollPane;
import javafx.stage.Modality;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.IOException;
import java.util.logging.Logger;

/**
 * Central place for modal windows. Keeping owner, modality and sizing in one place
 * prevents the main window from being resized when a dialog opens.
 */
public final class DialogService {

    private static final Logger LOG = AppLog.get(DialogService.class);

    private DialogService() {
    }

    public record LoadedDialog<T>(Dialog<T> dialog, FXMLLoader loader) {
    }

    public record LoadedWindow(Stage stage, FXMLLoader loader) {
    }

    public static <T> LoadedDialog<T> loadDialog(AppContext context, Window owner, String title,
                                                 String fxmlPath, double preferredWidth) throws IOException {
        FXMLLoader loader = context.loader(fxmlPath);
        Parent content = loader.load();

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
        scroll.setMaxHeight(bounds.getHeight() * 0.8);

        Dialog<T> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.initModality(owner == null ? Modality.APPLICATION_MODAL : Modality.WINDOW_MODAL);
        dialog.setResizable(true);
        dialog.setTitle(title);
        dialog.getDialogPane().setContent(scroll);
        dialog.getDialogPane().setPrefWidth(preferredWidth);
        ThemeManager.apply(dialog.getDialogPane());
        dialog.setOnShown(event -> {
            Window window = dialog.getDialogPane().getScene().getWindow();
            window.sizeToScene();
        });
        return new LoadedDialog<>(dialog, loader);
    }

    public static LoadedWindow loadWindow(AppContext context, Window owner, String title, String fxmlPath)
            throws IOException {
        FXMLLoader loader = context.loader(fxmlPath);
        Parent root = loader.load();
        ThemeManager.apply(root);

        Stage stage = new Stage();
        stage.initOwner(owner);
        stage.initModality(owner == null ? Modality.APPLICATION_MODAL : Modality.WINDOW_MODAL);
        stage.setTitle(title);
        stage.setScene(new Scene(root));
        stage.setResizable(true);
        stage.sizeToScene();
        return new LoadedWindow(stage, loader);
    }
}
