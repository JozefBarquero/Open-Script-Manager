package com.openscriptmanager.controllers;

import com.openscriptmanager.AppContext;
import com.openscriptmanager.BuildInfo;
import com.openscriptmanager.config.AppLog;
import com.openscriptmanager.config.SettingsRecord;
import com.openscriptmanager.i18n.I18n;
import com.openscriptmanager.models.Script;
import com.openscriptmanager.ui.DialogService;
import com.openscriptmanager.ui.SimpleIconsConsentDialog;
import com.openscriptmanager.ui.ThemeManager;
import com.openscriptmanager.ui.UiErrors;
import com.openscriptmanager.utils.ConfigManager;
import com.openscriptmanager.utils.TagService;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

public class MainController {

    private static final Logger LOG = AppLog.get(MainController.class);
    private static final String SETTINGS_VIEW = "/com/openscriptmanager/views/Settings.fxml";
    private static final String ABOUT_VIEW = "/com/openscriptmanager/views/About.fxml";
    private static final String SCRIPT_DIALOG_VIEW = "/com/openscriptmanager/views/ScriptDialog.fxml";

    private final AppContext context;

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

    private final ObservableList<Script> listaScripts = FXCollections.observableArrayList();
    private final ObservableList<String> todasLasEtiquetasGlobales = FXCollections.observableArrayList();
    private final Map<Script, VBox> mapTarjetas = new HashMap<>();
    private final PauseTransition searchDebounce = new PauseTransition(Duration.millis(250));

    private String filtroCategoria = "Todos";
    private String filtroEtiqueta = null;

    public MainController(AppContext context) {
        this.context = context;
    }

    @FXML
    public void initialize() {
        ConfigManager.init();
        boolean firstRun = ConfigManager.isFirstRun();
        ConfigManager.cargarConfiguracion(listaScripts, todasLasEtiquetasGlobales);
        context.registry().replace(listaScripts);
        context.scheduler().reload(listaScripts);

        btnCatTodos.setOnAction(e -> { filtroCategoria = "Todos"; filtroEtiqueta = null; aplicarFiltros(); });
        btnCatEjecucion.setOnAction(e -> { filtroCategoria = "Ejecucion"; filtroEtiqueta = null; aplicarFiltros(); });
        btnCatFavoritos.setOnAction(e -> { filtroCategoria = "Favoritos"; filtroEtiqueta = null; aplicarFiltros(); });

        searchDebounce.setOnFinished(event -> aplicarFiltros());
        txtBuscar.textProperty().addListener((observable, oldValue, newValue) -> searchDebounce.playFromStart());
        btnNuevoScript.setOnAction(e -> mostrarDialogoScript(null, e));
        listaScripts.addListener((ListChangeListener<Script>) change -> {
            actualizarLabelsEstado();
            context.registry().replace(listaScripts);
            context.scheduler().reload(listaScripts);
        });

        btnAbout.setOnAction(this::mostrarAbout);
        btnAjustes.setOnAction(this::mostrarSettings);
        btnTema.setOnAction(e -> alternarModoOscuro());

        for (Script script : listaScripts) {
            agregarListeners(script);
        }

        aplicarModoOscuro();
        actualizarEtiquetasUnicas();
        aplicarFiltros();
        ejecutarScriptsAutoInicio();
        lbVersionNum.setText(BuildInfo.version());
        context.api().startIfEnabled();

        if (ConfigManager.getLastError() != null && !ConfigManager.getLastError().isBlank()) {
            UiErrors.show(window(), I18n.t("error.loadSettings"), ConfigManager.getLastError());
        }
        if (!ConfigManager.getLoadWarnings().isEmpty()) {
            LOG.warning(String.join(" | ", ConfigManager.getLoadWarnings()));
        }
        if (firstRun) {
            Platform.runLater(this::firstWarning);
        }
        Platform.runLater(this::installShortcuts);
    }

    public ObservableList<Script> getScripts() {
        return listaScripts;
    }

    public ObservableList<String> getTags() {
        return todasLasEtiquetasGlobales;
    }

    public void saveWindowState(Stage stage) {
        ConfigManager.setWindowState(new SettingsRecord.WindowState(
                stage.getX(),
                stage.getY(),
                stage.getWidth(),
                stage.getHeight(),
                stage.isMaximized()));
    }

    public void detenerTodosLosScripts() {
        context.runtime().stopAll();
    }

    private void firstWarning() {
        ConfigManager.usarSimpleIcons = SimpleIconsConsentDialog.confirm(window());
        guardarConfiguracion();
    }

    private void alternarModoOscuro() {
        ConfigManager.modoOscuro = !ConfigManager.modoOscuro;
        aplicarModoOscuro();
        guardarConfiguracion();
    }

    private void aplicarModoOscuro() {
        ThemeManager.apply(rootPane);
        String resource = ConfigManager.modoOscuro ? "/com/openscriptmanager/images/light_mode.png"
                : "/com/openscriptmanager/images/dark_mode.png";
        try (var stream = getClass().getResourceAsStream(resource)) {
            if (stream != null) {
                btnTema.setGraphic(new ImageView(new Image(stream)));
            }
        } catch (IOException e) {
            LOG.log(Level.FINE, "No se pudo cargar el icono del tema", e);
        } catch (RuntimeException e) {
            LOG.log(Level.FINE, "No se pudo aplicar el icono del tema", e);
        }
    }

    private void agregarListeners(Script script) {
        script.enEjecucionProperty().addListener((observable, oldValue, newValue) -> actualizarLabelsEstado());
        script.favoritoProperty().addListener((observable, oldValue, newValue) -> {
            guardarConfiguracion();
            aplicarFiltros();
        });
        script.autoInicioProperty().addListener((observable, oldValue, newValue) -> guardarConfiguracion());
        script.habilitadoProperty().addListener((observable, oldValue, newValue) -> guardarConfiguracion());
    }

    private void ejecutarScriptsAutoInicio() {
        for (Script script : listaScripts) {
            if (script.isAutoInicio() && script.isHabilitado()) {
                context.runtime().start(script);
            }
        }
    }

    private void actualizarLabelsEstado() {
        int total = listaScripts.size();
        long ejecutando = listaScripts.stream().filter(Script::isEnEjecucion).count();
        if (lblTotalScripts != null) {
            lblTotalScripts.setText(I18n.t("main.total", total));
        }
        if (lblEjecucionScripts != null) {
            lblEjecucionScripts.setText(I18n.t("main.runningCount", ejecutando));
        }
    }

    private void actualizarEtiquetasUnicas() {
        TagService.syncGlobalTags(listaScripts, todasLasEtiquetasGlobales);
        if (filtroEtiqueta != null && !todasLasEtiquetasGlobales.contains(filtroEtiqueta)) {
            filtroEtiqueta = null;
        }

        vboxEtiquetas.getChildren().clear();
        if (todasLasEtiquetasGlobales.isEmpty()) {
            Label empty = new Label(I18n.t("main.noTags"));
            empty.getStyleClass().add("status-text");
            empty.setWrapText(true);
            empty.setMaxWidth(Double.MAX_VALUE);
            vboxEtiquetas.getChildren().add(empty);
        }
        for (String tag : todasLasEtiquetasGlobales) {
            Button button = new Button("# " + tag);
            button.setMaxWidth(Double.MAX_VALUE);
            button.getStyleClass().add("menu-button");
            if (tag.equals(filtroEtiqueta)) {
                button.getStyleClass().add("menu-button-active");
            }
            button.setOnAction(event -> {
                filtroEtiqueta = tag.equals(filtroEtiqueta) ? null : tag;
                aplicarFiltros();
            });
            button.setAccessibleText(I18n.t("main.accessible.filterTag", tag));

            ContextMenu contextMenu = new ContextMenu();
            MenuItem rename = new MenuItem(I18n.t("tag.rename"));
            rename.setOnAction(event -> renombrarEtiqueta(tag));
            MenuItem delete = new MenuItem(I18n.t("tag.delete"));
            delete.setOnAction(event -> eliminarEtiqueta(tag));
            contextMenu.getItems().addAll(rename, delete);
            button.setContextMenu(contextMenu);

            vboxEtiquetas.getChildren().add(button);
        }
    }

    private void renombrarEtiqueta(String oldTag) {
        renombrarEtiqueta(oldTag, window());
    }

    private String renombrarEtiqueta(String oldTag, Window owner) {
        TextInputDialog dialog = new TextInputDialog(oldTag);
        dialog.setTitle(I18n.t("tag.rename"));
        dialog.setHeaderText(I18n.t("tag.renameHeader", oldTag));
        if (owner != null) {
            dialog.initOwner(owner);
        }
        ThemeManager.apply(dialog.getDialogPane());
        Optional<String> result = dialog.showAndWait();
        String[] renamedTag = {null};
        result.map(String::trim)
                .filter(newTag -> !newTag.isEmpty() && !newTag.equals(oldTag))
                .ifPresent(newTag -> {
                    TagService.renameTag(listaScripts, todasLasEtiquetasGlobales, oldTag, newTag);
                    if (oldTag.equals(filtroEtiqueta)) {
                        filtroEtiqueta = newTag;
                    }
                    renamedTag[0] = newTag;
                    actualizarEtiquetasUnicas();
                    aplicarFiltros();
                    guardarConfiguracion();
                });
        return renamedTag[0];
    }

    private void eliminarEtiqueta(String tag) {
        eliminarEtiqueta(tag, window());
    }

    private boolean eliminarEtiqueta(String tag, Window owner) {
        long affected = listaScripts.stream()
                .filter(script -> script.getEtiquetas().contains(tag))
                .count();
        if (!UiErrors.confirm(owner, I18n.t("tag.delete"),
                I18n.t("tag.deleteConfirm", tag, affected))) {
            return false;
        }
        TagService.deleteTag(listaScripts, todasLasEtiquetasGlobales, tag);
        if (tag.equals(filtroEtiqueta)) {
            filtroEtiqueta = null;
        }
        actualizarEtiquetasUnicas();
        aplicarFiltros();
        guardarConfiguracion();
        return true;
    }

    @FXML
    private void gestionarEtiquetas() {
        Dialog<Void> dialog = new Dialog<>();
        dialog.initOwner(window());
        dialog.setTitle(I18n.t("tag.manageTitle"));
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        ThemeManager.apply(dialog.getDialogPane());

        Label hint = new Label(I18n.t("tag.manageHint"));
        hint.getStyleClass().add("status-text");
        hint.setWrapText(true);
        hint.setMinHeight(Region.USE_PREF_SIZE);

        TextField newTagField = new TextField();
        newTagField.setPromptText(I18n.t("tag.newTagPrompt"));
        newTagField.getStyleClass().add("text-field");
        HBox.setHgrow(newTagField, Priority.ALWAYS);
        Button addButton = new Button(I18n.t("tag.add"));
        addButton.getStyleClass().add("btn-secondary");

        Label errorLabel = new Label();
        errorLabel.getStyleClass().add("danger-title");
        errorLabel.setWrapText(true);
        errorLabel.setMinHeight(Region.USE_PREF_SIZE);
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);

        ListView<String> list = new ListView<>(todasLasEtiquetasGlobales);
        list.setPrefSize(320, 240);
        if (!todasLasEtiquetasGlobales.isEmpty()) {
            list.getSelectionModel().selectFirst();
        }

        Button renameButton = new Button(I18n.t("tag.rename"));
        renameButton.getStyleClass().add("btn-secondary");
        Button deleteButton = new Button(I18n.t("tag.delete"));
        deleteButton.getStyleClass().add("btn-danger");
        renameButton.disableProperty().bind(list.getSelectionModel().selectedItemProperty().isNull());
        deleteButton.disableProperty().bind(list.getSelectionModel().selectedItemProperty().isNull());

        Runnable createAction = () -> {
            String name = TagService.normalize(newTagField.getText());
            if (name.isEmpty()) {
                showTagError(errorLabel, I18n.t("tag.errorEmpty"));
                return;
            }
            if (!TagService.createTag(todasLasEtiquetasGlobales, name)) {
                showTagError(errorLabel, I18n.t("tag.errorDuplicate", name));
                return;
            }
            hideTagError(errorLabel);
            newTagField.clear();
            actualizarEtiquetasUnicas();
            aplicarFiltros();
            guardarConfiguracion();
            selectTag(list, name);
        };

        addButton.setOnAction(event -> createAction.run());
        newTagField.setOnAction(event -> createAction.run());
        newTagField.textProperty().addListener((observable, oldValue, newValue) -> hideTagError(errorLabel));

        renameButton.setOnAction(event -> {
            String selected = list.getSelectionModel().getSelectedItem();
            if (selected == null) {
                return;
            }
            String renamed = renombrarEtiqueta(selected, dialog.getDialogPane().getScene().getWindow());
            selectTag(list, renamed != null ? renamed : selected);
        });
        deleteButton.setOnAction(event -> {
            String selected = list.getSelectionModel().getSelectedItem();
            if (selected == null) {
                return;
            }
            Window owner = dialog.getDialogPane().getScene().getWindow();
            if (!eliminarEtiqueta(selected, owner)) {
                return;
            }
            if (!todasLasEtiquetasGlobales.isEmpty()) {
                list.getSelectionModel().selectFirst();
            }
        });

        HBox addRow = new HBox(5, newTagField, addButton);
        HBox actions = new HBox(8, renameButton, deleteButton);
        VBox content = new VBox(10, hint, addRow, errorLabel, list, actions);
        content.setPadding(new Insets(0, 4, 0, 4));
        dialog.getDialogPane().setContent(content);
        dialog.showAndWait();
    }

    private void showTagError(Label errorLabel, String message) {
        errorLabel.setText(message);
        errorLabel.setVisible(true);
        errorLabel.setManaged(true);
    }

    private void hideTagError(Label errorLabel) {
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
    }

    private void selectTag(ListView<String> list, String tag) {
        if (tag != null && todasLasEtiquetasGlobales.contains(tag)) {
            list.getSelectionModel().select(tag);
            list.scrollTo(tag);
        } else if (!todasLasEtiquetasGlobales.isEmpty()) {
            list.getSelectionModel().selectFirst();
        }
    }

    private void installShortcuts() {
        if (rootPane.getScene() == null) {
            return;
        }
        var accelerators = rootPane.getScene().getAccelerators();
        accelerators.put(new KeyCodeCombination(KeyCode.N, KeyCombination.SHORTCUT_DOWN),
                btnNuevoScript::fire);
        accelerators.put(new KeyCodeCombination(KeyCode.F, KeyCombination.SHORTCUT_DOWN),
                txtBuscar::requestFocus);
        accelerators.put(new KeyCodeCombination(KeyCode.F5), () -> {
            actualizarEtiquetasUnicas();
            aplicarFiltros();
        });
    }

    private void aplicarFiltros() {
        btnCatTodos.getStyleClass().removeAll("menu-button-active");
        btnCatEjecucion.getStyleClass().removeAll("menu-button-active");
        btnCatFavoritos.getStyleClass().removeAll("menu-button-active");

        switch (filtroCategoria) {
            case "Ejecucion" -> btnCatEjecucion.getStyleClass().add("menu-button-active");
            case "Favoritos" -> btnCatFavoritos.getStyleClass().add("menu-button-active");
            default -> btnCatTodos.getStyleClass().add("menu-button-active");
        }

        String search = txtBuscar.getText() == null ? "" : txtBuscar.getText().toLowerCase(Locale.ROOT);
        contenedorCuadrados.getChildren().clear();

        for (Script script : listaScripts) {
            boolean matchCategoria = true;
            if (filtroCategoria.equals("Ejecucion")) {
                matchCategoria = script.isEnEjecucion();
            } else if (filtroCategoria.equals("Favoritos")) {
                matchCategoria = script.isFavorito();
            }

            boolean matchEtiqueta = filtroEtiqueta == null || script.getEtiquetas().contains(filtroEtiqueta);
            boolean matchBusqueda = script.getTitulo().toLowerCase(Locale.ROOT).contains(search)
                    || script.getDescripcion().toLowerCase(Locale.ROOT).contains(search)
                    || script.getEtiquetas().stream().anyMatch(tag -> tag.toLowerCase(Locale.ROOT).contains(search))
                    || matchesExtension(script.getComando(), search);

            if (matchCategoria && matchEtiqueta && matchBusqueda) {
                contenedorCuadrados.getChildren().add(obtenerTarjetaScript(script));
            }
        }
        actualizarLabelsEstado();
    }

    private boolean matchesExtension(String command, String search) {
        if (command == null || search == null || !search.startsWith(".")) {
            return false;
        }
        String normalized = search.toLowerCase(Locale.ROOT);
        if (!normalized.matches("\\.[a-z0-9]{1,8}")) {
            return false;
        }
        return command.toLowerCase(Locale.ROOT).endsWith(normalized);
    }

    private VBox obtenerTarjetaScript(Script script) {
        return mapTarjetas.computeIfAbsent(script, key -> {
            try {
                FXMLLoader loader = context.loader("/com/openscriptmanager/views/ScriptCard.fxml");
                VBox tarjeta = loader.load();
                ScriptCardController cardController = loader.getController();
                cardController.initData(key, this);
                return tarjeta;
            } catch (IOException e) {
                LOG.log(Level.SEVERE, "No se pudo cargar la tarjeta de " + key.getTitulo(), e);
                return new VBox(new Label(I18n.t("error.loadCard", key.getTitulo())));
            }
        });
    }

    @FXML
    public void mostrarSettings(ActionEvent event) {
        try {
            DialogService.LoadedWindow window = DialogService.loadWindow(context, owner(event),
                    I18n.t("settingsWindow.title"), SETTINGS_VIEW);
            SettingsController controller = window.loader().getController();
            controller.initData(this::guardarConfiguracion, this::importarScripts);
            window.stage().showAndWait();
            aplicarModoOscuro();
            guardarConfiguracion();
        } catch (IOException e) {
            LOG.log(Level.SEVERE, "No se pudo abrir Ajustes", e);
            UiErrors.show(owner(event), I18n.t("error.openSettings"), I18n.t("error.installHint"), e);
        }
    }

    @FXML
    public void mostrarAbout(ActionEvent event) {
        try {
            DialogService.LoadedWindow window = DialogService.loadWindow(context, owner(event),
                    I18n.t("aboutWindow.title"), ABOUT_VIEW);
            window.stage().showAndWait();
        } catch (IOException e) {
            LOG.log(Level.SEVERE, "No se pudo abrir Acerca de", e);
            UiErrors.show(owner(event), I18n.t("error.openAbout"), I18n.t("error.installHint"), e);
        }
    }

    public void mostrarDialogoScript(Script scriptExistente, ActionEvent event) {
        try {
            String title = scriptExistente == null ? I18n.t("dialog.newTitle") : I18n.t("dialog.editTitle");
            String previousCommand = scriptExistente == null ? null : scriptExistente.getComando();
            DialogService.LoadedDialog<Script> loaded = DialogService.loadDialog(context,
                    owner(event), title, SCRIPT_DIALOG_VIEW, 840);
            Dialog<Script> dialog = loaded.dialog();

            ButtonType saveType = new ButtonType(I18n.t("dialog.save"), ButtonBar.ButtonData.OK_DONE);
            dialog.getDialogPane().getButtonTypes().addAll(saveType, ButtonType.CANCEL);

            ScriptDialogController controller = loaded.loader().getController();
            controller.initData(scriptExistente, this, dialog, saveType);
            dialog.setResultConverter(button -> button == saveType ? controller.obtenerScriptResultante() : null);

            Optional<Script> result = dialog.showAndWait();
            result.ifPresent(script -> {
                if (scriptExistente == null) {
                    listaScripts.add(script);
                    agregarListeners(script);
                }
                if (previousCommand != null && !previousCommand.equals(script.getComando())) {
                    ConfigManager.eliminarSiNoSeUsa(previousCommand, listaScripts);
                }
                ConfigManager.refreshContentHash(script);
                actualizarEtiquetasUnicas();
                aplicarFiltros();
                context.scheduler().reload(listaScripts);
                guardarConfiguracion();
            });
        } catch (IOException e) {
            LOG.log(Level.SEVERE, "No se pudo abrir el diálogo de script", e);
            UiErrors.show(owner(event), I18n.t("error.openScript"),
                    I18n.t("error.installHint"), e);
        }
    }

    public void eliminarScript(Script script) {
        context.runtime().stop(script);
        listaScripts.remove(script);
        ConfigManager.eliminarScriptFisico(script.getComando());
        mapTarjetas.remove(script);
        actualizarEtiquetasUnicas();
        aplicarFiltros();
        context.scheduler().reload(listaScripts);
        guardarConfiguracion();
        if (!ConfigManager.getLastError().isBlank()) {
            UiErrors.show(window(), I18n.t("error.deleteFile"), ConfigManager.getLastError());
        }
    }

    private void guardarConfiguracion() {
        try {
            ConfigManager.guardarConfiguracion(listaScripts, todasLasEtiquetasGlobales);
        } catch (RuntimeException e) {
            LOG.log(Level.SEVERE, "No se pudo guardar la configuración", e);
        }
    }

    private void importarScripts(List<com.openscriptmanager.persistence.ScriptRecord> records) {
        int added = 0;
        int skipped = 0;
        for (com.openscriptmanager.persistence.ScriptRecord record : records) {
            if (record.name() == null || record.name().isBlank()
                    || record.command() == null || record.command().isBlank()) {
                skipped++;
                continue;
            }
            Script existing = listaScripts.stream()
                    .filter(script -> script.getId().equals(record.id()))
                    .findFirst()
                    .orElse(null);
            if (existing != null) {
                LOG.warning(() -> "Se omite un script importado con ID duplicado: " + record.id());
                skipped++;
                continue;
            }
            Script script = ConfigManager.fromRecord(record);
            listaScripts.add(script);
            agregarListeners(script);
            added++;
        }
        for (Script script : listaScripts) {
            ConfigManager.refreshContentHash(script);
        }
        context.registry().replace(listaScripts);
        context.scheduler().reload(listaScripts);
        actualizarEtiquetasUnicas();
        aplicarFiltros();
        guardarConfiguracion();
        int finalAdded = added;
        int finalSkipped = skipped;
        LOG.info(() -> "Importación: " + finalAdded + " nuevos, " + finalSkipped + " omitidos");
    }

    private Window owner(ActionEvent event) {
        if (event != null && event.getSource() instanceof Node node && node.getScene() != null) {
            return node.getScene().getWindow();
        }
        return window();
    }

    private Window window() {
        return rootPane == null || rootPane.getScene() == null ? null : rootPane.getScene().getWindow();
    }
}
