package com.openscriptmanager.platform;

import com.openscriptmanager.i18n.I18n;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public final class TerminalService {

    private final String terminal;
    private final List<Process> openedTerminals = new CopyOnWriteArrayList<>();

    public TerminalService(String terminal) {
        this.terminal = terminal == null ? "" : terminal;
    }

    public static TerminalService detectDefault() {
        return new TerminalService(TerminalDetector.detect().orElse(""));
    }

    public boolean isAvailable() {
        return !terminal.isBlank();
    }

    public void openLog(Path logFile) throws IOException {
        if (!isAvailable()) {
            throw new IOException(I18n.t("error.noTerminal"));
        }
        if (logFile == null || !Files.isRegularFile(logFile)) {
            throw new IOException(I18n.t("error.logNotFound"));
        }
        Process process = new ProcessBuilder(TerminalCommandBuilder.build(terminal, logFile)).start();
        openedTerminals.add(process);
    }

    public void closeAll() {
        for (Process process : openedTerminals) {
            process.descendants().forEach(ProcessHandle::destroy);
            process.destroy();
        }
        openedTerminals.clear();
    }
}
