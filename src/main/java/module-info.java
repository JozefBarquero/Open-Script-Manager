module com.openscriptmanager {
    requires javafx.controls;
    requires javafx.fxml;

    requires com.fasterxml.jackson.databind;

    requires java.logging;
    requires java.net.http;
    requires jdk.httpserver;

    exports com.openscriptmanager;

    opens com.openscriptmanager to javafx.fxml;
    opens com.openscriptmanager.controllers to javafx.fxml;
    opens com.openscriptmanager.persistence to com.fasterxml.jackson.databind;
    opens com.openscriptmanager.config to com.fasterxml.jackson.databind;
    opens com.openscriptmanager.runtime to com.fasterxml.jackson.databind;
}
