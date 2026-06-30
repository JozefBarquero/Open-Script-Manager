package com.open.ScriptManager.controllers;

import com.open.ScriptManager.utils.AbrirEnNavegador;
import com.open.ScriptManager.utils.ViewUtils;
import javafx.fxml.FXMLLoader;

import com.open.ScriptManager.models.Script;
import com.open.ScriptManager.utils.ConfigManager;
import com.open.ScriptManager.utils.ScriptRunner;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public class MainController {

    @FXML private BorderPane rootPane;
    @FXML private FlowPane contenedorCuadrados;
    @FXML private TextField txtBuscar;
    @FXML private Button btnNuevoScript;
    @FXML private Button btnTema;

    @FXML private Button btnCatTodos;
    @FXML private Button btnCatEjecucion;
    @FXML private Button btnCatFavoritos;
    @FXML private VBox vboxEtiquetas;

    @FXML private Label lblTotalScripts;
    @FXML private Label lblEjecucionScripts;

    @FXML private Label lbVersionNum;
    @FXML private Button btnAbout;
    @FXML private Button btnAjustes;

    private ObservableList<Script> listaScripts = FXCollections.observableArrayList();
    private ObservableList<String> todasLasEtiquetasGlobales = FXCollections.observableArrayList();
    private Map<Script, VBox> mapTarjetas = new HashMap<>();

    private String filtroCategoria = "Todos";
    private String filtroEtiqueta = null;

    @FXML
    public void initialize() {
        if (!ConfigManager.comprobarScript()){firstWarning();}
        ConfigManager.init();
        ConfigManager.cargarConfiguracion(listaScripts, todasLasEtiquetasGlobales);

        btnCatTodos.setOnAction(e -> { filtroCategoria = "Todos"; filtroEtiqueta = null; aplicarFiltros(); });
        btnCatEjecucion.setOnAction(e -> { filtroCategoria = "Ejecucion"; filtroEtiqueta = null; aplicarFiltros(); });
        btnCatFavoritos.setOnAction(e -> { filtroCategoria = "Favoritos"; filtroEtiqueta = null; aplicarFiltros(); });

        txtBuscar.textProperty().addListener((obs, old, newValue) -> aplicarFiltros());
        btnNuevoScript.setOnAction(e -> mostrarDialogoScript(null, e));
        listaScripts.addListener((ListChangeListener<Script>) c -> actualizarLabelsEstado());

        btnAbout.setOnAction(e -> mostrarAbout(e));
        btnAjustes.setOnAction(e -> mostrarSettings(e));

        btnTema.setOnAction(e -> alternarModoOscuro());
        aplicarModoOscuro();

        for (Script s : listaScripts) {
            agregarListeners(s);
        }

        actualizarEtiquetasUnicas();
        aplicarFiltros();
        ejecutarScriptsAutoInicio();

        lbVersionNum.setText("0.1-BETA");
    }

    public void detenerTodosLosScripts() {
        if (listaScripts != null) {
            for (Script script : listaScripts) {
                if (script.isEnEjecucion() && script.getProcess() != null) {
                    Process process = script.getProcess();
                    try {
                        process.descendants().forEach(ProcessHandle::destroyForcibly);
                        process.destroyForcibly();
                    } catch (Exception e) {
                        System.err.println("No se pudo detener el script: " + script.getTitulo());
                        e.printStackTrace();
                    }
                }
            }
        }
    }

    private void firstWarning() {
        alternarModoOscuro();
        ButtonType btnAceptar = new ButtonType("Activar");
        ButtonType btnNoUsar = new ButtonType("Ahora no");

        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Función Opcional");

        alert.setHeaderText("Asignación automática de íconos");

        Text texto1 = new Text("Para mejorar la identificación visual, la aplicación puede analizar tus scripts y asignarles un ícono automáticamente. ");
        Text texto2 = new Text("Este análisis se realiza de forma estrictamente local; tu código nunca sale de tu equipo.\n\n");
        Text texto3 = new Text("Al activar esta opción, aceptas los ");

        Hyperlink link = new Hyperlink("Términos de Simple Icons");
        link.setOnAction(e -> {
            AbrirEnNavegador.openURL("https://github.com/simple-icons/simple-icons/blob/develop/DISCLAIMER.md");
        });
        link.setStyle("-fx-border-color: transparent; -fx-padding: 0;");

        Text texto4 = new Text(".\n\nPuedes habilitar o deshabilitar esta función en los ajustes en cualquier momento.");

        TextFlow textFlow = new TextFlow(texto1, texto2, texto3, link, texto4);

        textFlow.setPrefWidth(450);
        textFlow.setLineSpacing(4);

        alert.getDialogPane().setContent(textFlow);
        alert.getDialogPane().setMinHeight(Region.USE_PREF_SIZE);

        alert.getButtonTypes().setAll(btnAceptar, btnNoUsar);

        Optional<ButtonType> result = alert.showAndWait();
        ConfigManager.usarSimpleIcons = result.isPresent() && result.get() == btnAceptar;
    }

    private void alternarModoOscuro() {
        ConfigManager.modoOscuro = !ConfigManager.modoOscuro;
        aplicarModoOscuro();
        ConfigManager.guardarConfiguracion(listaScripts, todasLasEtiquetasGlobales);
    }

    private void aplicarModoOscuro() {
        if (ConfigManager.modoOscuro) {
            if (!rootPane.getStyleClass().contains("dark-mode")) {
                rootPane.getStyleClass().add("dark-mode");
            }
            try { btnTema.setGraphic(new ImageView(new Image(getClass().getResourceAsStream("/com/open/ScriptManager/images/light_mode.png")))); } catch (Exception ignored) {}
        } else {
            rootPane.getStyleClass().remove("dark-mode");
            try { btnTema.setGraphic(new ImageView(new Image(getClass().getResourceAsStream("/com/open/ScriptManager/images/dark_mode.png")))); } catch (Exception ignored) {}
        }
    }

    private void agregarListeners(Script s) {
        s.enEjecucionProperty().addListener((obs, old, newVal) -> actualizarLabelsEstado());
        s.favoritoProperty().addListener((obs, old, newVal) -> {
            ConfigManager.guardarConfiguracion(listaScripts, todasLasEtiquetasGlobales);
            aplicarFiltros();
        });
        s.autoInicioProperty().addListener((obs, old, newVal) -> {
            ConfigManager.guardarConfiguracion(listaScripts, todasLasEtiquetasGlobales);
        });
    }

    private void ejecutarScriptsAutoInicio() {
        for (Script s : listaScripts) {
            if (s.isAutoInicio()) ScriptRunner.ejecutar(s);
        }
    }

    private void actualizarLabelsEstado() {
        int total = listaScripts.size();
        int ejecutando = (int) listaScripts.stream().filter(Script::isEnEjecucion).count();
        if (lblTotalScripts != null) lblTotalScripts.setText("Total scripts: " + total);
        if (lblEjecucionScripts != null) lblEjecucionScripts.setText("Scripts en ejecución: " + ejecutando);
    }

    private void actualizarEtiquetasUnicas() {
        for (Script s : listaScripts) {
            for (String tag : s.getEtiquetas()) {
                if (!todasLasEtiquetasGlobales.contains(tag)) todasLasEtiquetasGlobales.add(tag);
            }
        }
        ConfigManager.guardarConfiguracion(listaScripts, todasLasEtiquetasGlobales);

        vboxEtiquetas.getChildren().clear();
        for (String tag : todasLasEtiquetasGlobales) {
            Button btnTag = new Button("# " + tag);
            btnTag.setMaxWidth(Double.MAX_VALUE);
            btnTag.getStyleClass().add("menu-button");

            if (tag.equals(filtroEtiqueta)) btnTag.getStyleClass().add("menu-button-active");

            btnTag.setOnAction(e -> {
                filtroEtiqueta = tag.equals(filtroEtiqueta) ? null : tag;
                aplicarFiltros();
            });
            vboxEtiquetas.getChildren().add(btnTag);
        }
    }

    private void aplicarFiltros() {
        btnCatTodos.getStyleClass().removeAll("menu-button-active");
        btnCatEjecucion.getStyleClass().removeAll("menu-button-active");
        btnCatFavoritos.getStyleClass().removeAll("menu-button-active");

        if (filtroCategoria.equals("Todos")) btnCatTodos.getStyleClass().add("menu-button-active");
        else if (filtroCategoria.equals("Ejecucion")) btnCatEjecucion.getStyleClass().add("menu-button-active");
        else if (filtroCategoria.equals("Favoritos")) btnCatFavoritos.getStyleClass().add("menu-button-active");

        String search = txtBuscar.getText().toLowerCase();
        contenedorCuadrados.getChildren().clear();

        for (Script script : listaScripts) {
            boolean matchCategoria = true;
            if (filtroCategoria.equals("Ejecucion")) matchCategoria = script.isEnEjecucion();
            else if (filtroCategoria.equals("Favoritos")) matchCategoria = script.isFavorito();

            boolean matchEtiqueta = filtroEtiqueta == null || script.getEtiquetas().contains(filtroEtiqueta);
            boolean matchBusqueda = script.getTitulo().toLowerCase().contains(search) || script.getDescripcion().toLowerCase().contains(search);

            if (matchCategoria && matchEtiqueta && matchBusqueda) {
                contenedorCuadrados.getChildren().add(obtenerTarjetaScript(script));
            }
        }
        actualizarEtiquetasUnicas();
        actualizarLabelsEstado();
    }











    private VBox obtenerTarjetaScript(Script script) {
        if (!mapTarjetas.containsKey(script)) {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/open/ScriptManager/views/ScriptCard.fxml"));
                VBox tarjeta = loader.load();
                ScriptCardController cardController = loader.getController();
                cardController.initData(script, this);
                mapTarjetas.put(script, tarjeta);
            } catch (IOException e) {
                e.printStackTrace();
                return new VBox(new Label("Error cargando tarjeta"));
            }
        }
        return mapTarjetas.get(script);
    }












    @FXML
    public void mostrarSettings(javafx.event.ActionEvent event) {
        try {
            Stage dialogStage = new Stage();
            dialogStage.setTitle("Ajustes de Open Script Manager");

            dialogStage.initModality(Modality.APPLICATION_MODAL);

            if (event != null && event.getSource() instanceof javafx.scene.Node) {
                javafx.scene.Node source = (javafx.scene.Node) event.getSource();
                dialogStage.initOwner(source.getScene().getWindow());
            }

            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/open/ScriptManager/views/Settings.fxml"));
            Parent root = loader.load();

            Scene scene = new Scene(root);

            if (ConfigManager.modoOscuro) {
                scene.getStylesheets().add(getClass().getResource("/com/open/ScriptManager/css/styles.css").toExternalForm());
                root.getStyleClass().add("dark-mode");
            }

            dialogStage.setScene(scene);
            dialogStage.showAndWait();

        } catch (IOException e) {
            System.err.println("Error al cargar la vista de Ajustes (Settings.fxml)");
            e.printStackTrace();
        }
    }
    @FXML
    public void mostrarAbout(javafx.event.ActionEvent event) {
        try {
            Stage dialogStage = new Stage();
            dialogStage.setTitle("Acerca de Open Script Manager");

            dialogStage.initModality(Modality.APPLICATION_MODAL);

            javafx.scene.Node source = (javafx.scene.Node) event.getSource();
            dialogStage.initOwner(source.getScene().getWindow());

            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/open/ScriptManager/views/About.fxml"));
            Parent root = loader.load();

            Scene scene = new Scene(root);

            if (ConfigManager.modoOscuro) {
                scene.getStylesheets().add(getClass().getResource("/com/open/ScriptManager/css/styles.css").toExternalForm());
                root.getStyleClass().add("dark-mode");
            }

            dialogStage.setScene(scene);
            dialogStage.showAndWait();

        } catch (IOException e) {
            System.err.println("Error al cargar la vista de Acerca de (About.fxml)");
            e.printStackTrace();
        }
    }

    public void mostrarDialogoScript(Script scriptExistente, javafx.event.ActionEvent event) {
        Dialog<Script> dialog = new Dialog<>();

        if (event != null && event.getSource() instanceof javafx.scene.Node) {
            javafx.scene.Node source = (javafx.scene.Node) event.getSource();
            dialog.initOwner(source.getScene().getWindow());
        }

        ButtonType btnGuardarType = new ButtonType("Guardar Cambios", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(btnGuardarType, ButtonType.CANCEL);

        try {
            String titulo = (scriptExistente == null) ? "Crear Nuevo Script" : "Propiedades del Script";
            dialog.setTitle(titulo);

            if (ConfigManager.modoOscuro) {
                dialog.getDialogPane().getStylesheets().add(getClass().getResource("/com/open/ScriptManager/css/styles.css").toExternalForm());
                dialog.getDialogPane().getStyleClass().add("dark-mode");
            }

            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/open/ScriptManager/views/ScriptDialog.fxml"));
            javafx.scene.layout.Region layout = loader.load();
            dialog.getDialogPane().setContent(layout);

            ScriptDialogController dialogController = loader.getController();
            dialogController.initData(scriptExistente, this, dialog, btnGuardarType);

            dialog.setResultConverter(dialogButton -> {
                if (dialogButton == btnGuardarType) {
                    return dialogController.obtenerScriptResultante();
                }
                return null;
            });

            Optional<Script> result = dialog.showAndWait();
            result.ifPresent(script -> {
                if (scriptExistente == null) {
                    listaScripts.add(script);
                    agregarListeners(script);
                }
                actualizarEtiquetasUnicas();
                aplicarFiltros();
            });

        } catch (IOException e) {
            System.err.println("Error al cargar el diálogo de Script");
            e.printStackTrace();
        }
    }














    public ObservableList<String> getTodasLasEtiquetasGlobales() {
        return todasLasEtiquetasGlobales;
    }

    public void eliminarScript(Script scriptExistente) {
        listaScripts.remove(scriptExistente);
        ConfigManager.eliminarScriptFisico(scriptExistente.getComando()); // Elimina archivo
        ConfigManager.guardarConfiguracion(listaScripts, todasLasEtiquetasGlobales);
        mapTarjetas.remove(scriptExistente);
        aplicarFiltros();
    }
}



