module com.open.ScriptManager {
    requires javafx.controls;
    requires javafx.fxml;
    requires javafx.web;

    requires org.controlsfx.controls;
    requires com.dlsc.formsfx;
    requires net.synedra.validatorfx;
    requires org.kordamp.ikonli.javafx;
    requires org.kordamp.bootstrapfx.core;
    requires eu.hansolo.tilesfx;
    requires java.desktop;

    exports com.open.ScriptManager.controllers;

    opens com.open.ScriptManager to javafx.fxml;
    opens com.open.ScriptManager.controllers to javafx.fxml;

    exports com.open.ScriptManager;
}