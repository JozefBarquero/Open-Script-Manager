package com.openscriptmanager.ui;

import com.openscriptmanager.config.AppLog;
import com.openscriptmanager.i18n.I18n;
import com.openscriptmanager.platform.BrowserService;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Hyperlink;
import javafx.scene.layout.Region;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.Window;

import java.io.IOException;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class SimpleIconsConsentDialog {

    private static final Logger LOG = AppLog.get(SimpleIconsConsentDialog.class);

    private SimpleIconsConsentDialog() {
    }

    public static boolean confirm(Window owner) {
        ButtonType activate = new ButtonType(I18n.t("first.activate"));
        ButtonType notNow = new ButtonType(I18n.t("first.notNow"));

        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle(I18n.t("first.title"));
        alert.setHeaderText(I18n.t("first.header"));
        if (owner != null) {
            alert.initOwner(owner);
        }

        Text intro = new Text(I18n.t("first.intro") + " ");
        Text local = new Text(I18n.t("first.local") + "\n\n");
        Text terms = new Text(I18n.t("first.accept") + " ");
        Hyperlink link = new Hyperlink(I18n.t("first.terms"));
        link.setStyle("-fx-border-color: transparent; -fx-padding: 0;");
        link.setOnAction(event -> openTerms());
        Text close = new Text(".\n\n" + I18n.t("first.footer"));

        TextFlow flow = new TextFlow(intro, local, terms, link, close);
        flow.setPrefWidth(450);
        flow.setLineSpacing(4);

        alert.getDialogPane().setContent(flow);
        alert.getDialogPane().setMinHeight(Region.USE_PREF_SIZE);
        alert.getButtonTypes().setAll(activate, notNow);
        ThemeManager.apply(alert.getDialogPane());

        Optional<ButtonType> result = alert.showAndWait();
        return result.isPresent() && result.get() == activate;
    }

    private static void openTerms() {
        try {
            BrowserService.open("https://github.com/simple-icons/simple-icons/blob/develop/DISCLAIMER.md");
        } catch (IOException e) {
            LOG.log(Level.WARNING, "No se pudieron abrir los términos de Simple Icons", e);
        }
    }
}
