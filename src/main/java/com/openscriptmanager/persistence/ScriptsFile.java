package com.openscriptmanager.persistence;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ScriptsFile(int schemaVersion, List<ScriptRecord> scripts) {

    public static final int CURRENT_SCHEMA = 1;

    public ScriptsFile {
        if (schemaVersion <= 0) {
            schemaVersion = CURRENT_SCHEMA;
        }
        scripts = scripts == null ? List.of() : List.copyOf(scripts);
    }
}
