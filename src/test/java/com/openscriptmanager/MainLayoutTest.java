package com.openscriptmanager;

import org.junit.jupiter.api.Test;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;

class MainLayoutTest {

    @Test
    void mainLayoutDoesNotForceItsPreferredSize() throws Exception {
        try (InputStream input = getClass().getResourceAsStream("/com/openscriptmanager/views/Main.fxml")) {
            assertThat(input).isNotNull();
            var document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(input);
            var root = document.getDocumentElement();

            assertThat(root.getTagName()).isEqualTo("BorderPane");
            assertThat(root.getAttribute("maxWidth")).isNotEqualTo("-Infinity");
            assertThat(root.getAttribute("maxHeight")).isNotEqualTo("-Infinity");
            assertThat(root.getAttribute("minWidth")).isNotEqualTo("-Infinity");
            assertThat(root.getAttribute("minHeight")).isNotEqualTo("-Infinity");
        }
    }

    @Test
    void buildVersionIsAvailable() {
        assertThat(BuildInfo.version()).isNotBlank().isNotEqualTo("dev");
    }
}
