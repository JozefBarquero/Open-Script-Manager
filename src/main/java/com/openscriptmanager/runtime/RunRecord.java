package com.openscriptmanager.runtime;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record RunRecord(
        String runId,
        String scriptId,
        String scriptName,
        String trigger,
        String startedAt,
        String finishedAt,
        Integer exitCode,
        String logFile,
        boolean timedOut,
        String error) {
}
