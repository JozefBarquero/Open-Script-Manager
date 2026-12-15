package com.openscriptmanager;

import com.openscriptmanager.config.AppLog;
import com.openscriptmanager.config.SettingsRecord;
import com.openscriptmanager.controllers.MainController;
import com.openscriptmanager.ui.ThemeManager;
import com.openscriptmanager.utils.ConfigManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.io.InputStream;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

public class MainApp extends Application {

    private static final Logger LOG = AppLog.get(MainApp.class);
    private static final double DEFAULT_WIDTH = 1100;
    private static final double DEFAULT_HEIGHT = 700;
    private static final double MIN_WIDTH = 920;
    private static final double MIN_HEIGHT = 600;

    private AppContext context;

    @Override
    public void start(Stage primaryStage) throws Exception {
        ConfigManager.init();
        context = new AppContext();
        context.runtime().cleanupOrphans();

        FXMLLoader loader = context.loader("/com/openscriptmanager/views/Main.fxml");
        Parent root = loader.load();
        MainController controller = loader.getController();

        Image icon = loadIcon();
        if (icon != null) {
            primaryStage.getIcons().add(icon);
        }

        primaryStage.setTitle("Open Script Manager");
        primaryStage.setScene(new Scene(root));
        primaryStage.setMinWidth(MIN_WIDTH);
        primaryStage.setMinHeight(MIN_HEIGHT);
        restoreWindowState(primaryStage);
        ThemeManager.apply(root);
        primaryStage.show();

        primaryStage.setOnCloseRequest(event -> shutdown(primaryStage, controller));
    }

    private void shutdown(Stage stage, MainController controller) {
        try {
            controller.saveWindowState(stage);
            ConfigManager.saveNow(controller.getScripts(), controller.getTags());
        } catch (RuntimeException e) {
            LOG.log(Level.SEVERE, "No se pudo guardar el estado al cerrar", e);
        }
        context.shutdown();
        Platform.exit();
    }

    private void restoreWindowState(Stage stage) {
        SettingsRecord.WindowState state = ConfigManager.getWindowState();
        boolean hasSize = Double.isFinite(state.width()) && state.width() >= MIN_WIDTH
                && Double.isFinite(state.height()) && state.height() >= MIN_HEIGHT;
        stage.setWidth(hasSize ? state.width() : DEFAULT_WIDTH);
        stage.setHeight(hasSize ? state.height() : DEFAULT_HEIGHT);

        boolean hasPosition = Double.isFinite(state.x()) && Double.isFinite(state.y())
                && state.x() >= 0 && state.y() >= 0;
        if (hasPosition) {
            stage.setX(state.x());
            stage.setY(state.y());
        } else {
            stage.centerOnScreen();
        }
        if (state.maximized()) {
            stage.setMaximized(true);
        }
    }

    private Image loadIcon() {
        try (InputStream stream = getClass().getResourceAsStream("/com/openscriptmanager/images/OSM-ICO.png")) {
            return stream == null ? null : new Image(stream);
        } catch (Exception e) {
            LOG.log(Level.WARNING, "No se pudo cargar el icono de la aplicación", e);
            return null;
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
