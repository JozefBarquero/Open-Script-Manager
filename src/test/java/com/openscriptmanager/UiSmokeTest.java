package com.openscriptmanager;

import com.openscriptmanager.i18n.I18n;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "DISPLAY", matches = ".+")
class UiSmokeTest {

    private static final List<String> VIEWS = List.of(
            "Settings.fxml",
            "ScriptDialog.fxml",
            "LogViewer.fxml",
            "About.fxml",
            "ScriptCard.fxml");

    @BeforeAll
    static void startToolkit() throws InterruptedException {
        CountDownLatch ready = new CountDownLatch(1);
        Platform.startup(ready::countDown);
        assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void loadsEveryControllerWithoutMissingFields() throws Exception {
        AppContext context = new AppContext();
        for (String view : VIEWS) {
            CompletableFuture<Void> loaded = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    javafx.fxml.FXMLLoader loader = context.loader("/com/openscriptmanager/views/" + view);
                    loader.load();
                    Object controller = loader.getController();
                    assertThat(controller).as(view).isNotNull();
                    loaded.complete(null);
                } catch (Exception e) {
                    loaded.completeExceptionally(e);
                }
            });
            loaded.get(10, TimeUnit.SECONDS);
        }
    }

    @Test
    void settingsParagraphsKeepTheirWrappedHeight() throws Exception {
        CompletableFuture<Double> height = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                AppContext context = new AppContext();
                Parent root = context.loader("/com/openscriptmanager/views/Settings.fxml").load();
                assertThat(root).isInstanceOf(ScrollPane.class);
                ScrollPane scroll = (ScrollPane) root;
                new Scene(scroll, 440, 560);
                scroll.applyCss();
                scroll.resize(440, 560);
                scroll.layout();

                Label description = null;
                for (Node node : scroll.getContent().lookupAll(".label")) {
                    if (node instanceof Label label && label.isWrapText()
                            && I18n.t("settings.iconsDesc").equals(label.getText())) {
                        description = label;
                    }
                }
                assertThat(description).isNotNull();
                height.complete(description.getHeight());
            } catch (Throwable t) {
                height.completeExceptionally(t);
            }
        });
        assertThat(height.get(10, TimeUnit.SECONDS)).isGreaterThan(16.0);
    }
}
