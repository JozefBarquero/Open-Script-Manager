package com.openscriptmanager.persistence;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;
import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ScriptRecord(
        String id,
        String name,
        String description,
        String command,
        boolean favorite,
        boolean autoStart,
        boolean enabled,
        List<String> tags,
        String icon,
        String contentHash,
        int timeoutSeconds,
        String workingDirectory,
        List<String> arguments,
        int scheduleMinutes,
        Map<String, String> environment,
        boolean restartOnFailure) {

    public ScriptRecord {
        tags = tags == null ? List.of() : List.copyOf(tags);
        icon = icon == null ? "" : icon;
        contentHash = contentHash == null ? "" : contentHash;
        timeoutSeconds = Math.max(0, timeoutSeconds);
        workingDirectory = workingDirectory == null ? "" : workingDirectory;
        arguments = arguments == null ? List.of() : List.copyOf(arguments);
        scheduleMinutes = Math.max(0, scheduleMinutes);
        environment = environment == null ? Map.of() : Map.copyOf(environment);
    }

    public ScriptRecord(String id, String name, String description, String command, boolean favorite,
                        boolean autoStart, boolean enabled, List<String> tags, String icon, String contentHash) {
        this(id, name, description, command, favorite, autoStart, enabled, tags, icon, contentHash,
                0, "", List.of(), 0, Map.of(), false);
    }
}
