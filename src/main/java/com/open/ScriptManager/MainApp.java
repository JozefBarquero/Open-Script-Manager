package com.open.ScriptManager;

import com.open.ScriptManager.controllers.MainController;
import com.open.ScriptManager.models.Sesion;
import com.open.ScriptManager.utils.SearchTerminal;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.image.Image;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.awt.*;
import java.util.Objects;

public class MainApp extends Application {

    @Override
    public void start(Stage primaryStage) throws Exception {
        FXMLLoader loader = new FXMLLoader(Objects.requireNonNull(getClass().getResource("/com/open/ScriptManager/views/Main.fxml")));
        Parent root = loader.load();

        Image icono = new Image(getClass().getResourceAsStream("/com/open/ScriptManager/images/OSM-ICO.png"));

        primaryStage.getIcons().add(icono);

        MainController controller = loader.getController();

        primaryStage.setTitle("Open Script Manager");
        primaryStage.setScene(new Scene(root, 1100, 650));
        primaryStage.setMinWidth(1100);
        primaryStage.setMinHeight(650);


        primaryStage.show();

        SearchTerminal searchTerminal = new SearchTerminal();
        Sesion sesion = new Sesion(searchTerminal.searchName());
        Sesion.setInstancia(sesion);
        System.out.println(sesion.getTerminal());

        Platform.setImplicitExit(false);

        /*
        primaryStage.setOnCloseRequest(event -> {
            if (com.open.ScriptManager.utils.ConfigManager.minimizarBandeja && SystemTray.isSupported()) {
                event.consume();
                primaryStage.hide();
                mostrarIconoBandeja(primaryStage, controller);
            } else {
                System.out.println("Deteniendo scripts activos:");
                if (controller != null) {
                    controller.detenerTodosLosScripts();
                }
                Platform.exit();
                System.exit(0);
            }
        });
        */

    }





/*
    private void mostrarIconoBandeja(Stage stage, MainController controller) {
        if (!SystemTray.isSupported()) return;
        SystemTray tray = SystemTray.getSystemTray();

        Image image = Toolkit.getDefaultToolkit().getImage(getClass().getResource("/com/open/ScriptManager/images/terminal.png"));
        TrayIcon trayIcon = new TrayIcon(image, "Open Script Manager");
        trayIcon.setImageAutoSize(true);

        PopupMenu popup = new PopupMenu();

        MenuItem openItem = new MenuItem("Abrir");
        openItem.addActionListener(e -> Platform.runLater(() -> {
            stage.show();
            stage.setIconified(false);
            stage.toFront();
            tray.remove(trayIcon);
        }));

        MenuItem exitItem = new MenuItem("Salir");
        exitItem.addActionListener(e -> {
            System.out.println("Deteniendo scripts activos desde la bandeja...");
            if (controller != null) {
                controller.detenerTodosLosScripts();
            }
            Platform.exit();
            System.exit(0);
        });

        popup.add(openItem);
        popup.addSeparator();
        popup.add(exitItem);
        trayIcon.setPopupMenu(popup);

        trayIcon.addActionListener(e -> Platform.runLater(() -> {
            stage.show();
            stage.setIconified(false);
            stage.toFront();
            tray.remove(trayIcon);
        }));

        trayIcon.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getButton() == java.awt.event.MouseEvent.BUTTON1) {
                    Platform.runLater(() -> {
                        stage.show();
                        stage.setIconified(false);
                        stage.toFront();
                        tray.remove(trayIcon);
                    });
                }
            }
        });

        try {
            tray.add(trayIcon);
        } catch (AWTException e) {
            e.printStackTrace();
        }
    }*/








    public static void main(String[] args) {
        launch(args);
    }
}