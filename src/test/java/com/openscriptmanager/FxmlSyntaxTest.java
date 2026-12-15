package com.openscriptmanager;

import org.junit.jupiter.api.Test;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FxmlSyntaxTest {

    private static final List<String> VIEWS = List.of(
            "Main.fxml",
            "ScriptCard.fxml",
            "ScriptDialog.fxml",
            "Settings.fxml",
            "About.fxml",
            "LogViewer.fxml");

    @Test
    void everyViewIsWellFormedXml() throws Exception {
        for (String view : VIEWS) {
            String resource = "/com/openscriptmanager/views/" + view;
            try (InputStream input = getClass().getResourceAsStream(resource)) {
                assertThat(input).as(resource).isNotNull();
                var document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(input);
                assertThat(document.getDocumentElement()).as(resource).isNotNull();
            }
        }
    }
}
