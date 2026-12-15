package com.openscriptmanager.models;

import javafx.beans.property.*;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.util.UUID;

public class Script {
    private final String id;
    private final StringProperty titulo;
    private final StringProperty descripcion;
    private final StringProperty comando;
    private final BooleanProperty enEjecucion;
    private final BooleanProperty habilitado;
    private final LongProperty pid;
    private final StringProperty logFilePath;

    private final BooleanProperty favorito;
    private final BooleanProperty autoInicio;
    private final BooleanProperty restartOnFailure;
    private final ObservableList<String> etiquetas;
    private final ObservableList<String> argumentos;
    private final javafx.collections.ObservableMap<String, String> entorno;
    private final IntegerProperty timeoutSeconds;
    private final IntegerProperty scheduleMinutes;
    private final StringProperty workingDirectory;

    private final StringProperty icono;
    private String contentHash = "";

    private volatile Process process;

    public Script(String titulo, String descripcion, String comando) {
        this(UUID.randomUUID().toString(), titulo, descripcion, comando);
    }

    public Script(String id, String titulo, String descripcion, String comando) {
        this.id = id == null || id.isBlank() ? UUID.randomUUID().toString() : id;
        this.titulo = new SimpleStringProperty(titulo);
        this.descripcion = new SimpleStringProperty(descripcion);
        this.comando = new SimpleStringProperty(comando);
        this.enEjecucion = new SimpleBooleanProperty(false);
        this.habilitado = new SimpleBooleanProperty(true);
        this.pid = new SimpleLongProperty(-1);
        this.logFilePath = new SimpleStringProperty("");

        this.favorito = new SimpleBooleanProperty(false);
        this.autoInicio = new SimpleBooleanProperty(false);
        this.restartOnFailure = new SimpleBooleanProperty(false);
        this.etiquetas = FXCollections.observableArrayList();
        this.argumentos = FXCollections.observableArrayList();
        this.entorno = FXCollections.observableHashMap();
        this.timeoutSeconds = new SimpleIntegerProperty(0);
        this.scheduleMinutes = new SimpleIntegerProperty(0);
        this.workingDirectory = new SimpleStringProperty("");
        this.icono = new SimpleStringProperty("");
    }

    public String getId() { return id; }

    public String getTitulo() { return titulo.get(); }
    public StringProperty tituloProperty() { return titulo; }

    public String getDescripcion() { return descripcion.get(); }
    public StringProperty descripcionProperty() { return descripcion; }

    public String getComando() { return comando.get(); }
    public StringProperty comandoProperty() { return comando; }

    public boolean isEnEjecucion() { return enEjecucion.get(); }
    public BooleanProperty enEjecucionProperty() { return enEjecucion; }
    public void setEnEjecucion(boolean estado) { this.enEjecucion.set(estado); }

    public boolean isHabilitado() { return habilitado.get(); }
    public BooleanProperty habilitadoProperty() { return habilitado; }
    public void setHabilitado(boolean estado) { this.habilitado.set(estado); }

    public String getContentHash() { return contentHash; }
    public void setContentHash(String contentHash) { this.contentHash = contentHash == null ? "" : contentHash; }

    public long getPid() { return pid.get(); }
    public LongProperty pidProperty() { return pid; }
    public void setPid(long pid) { this.pid.set(pid); }

    public String getLogFilePath() { return logFilePath.get(); }
    public void setLogFilePath(String path) { this.logFilePath.set(path); }

    public boolean isFavorito() { return favorito.get(); }
    public BooleanProperty favoritoProperty() { return favorito; }
    public void setFavorito(boolean fav) { this.favorito.set(fav); }

    public boolean isAutoInicio() { return autoInicio.get(); }
    public BooleanProperty autoInicioProperty() { return autoInicio; }
    public void setAutoInicio(boolean auto) { this.autoInicio.set(auto); }

    public boolean isRestartOnFailure() { return restartOnFailure.get(); }
    public BooleanProperty restartOnFailureProperty() { return restartOnFailure; }
    public void setRestartOnFailure(boolean restart) { this.restartOnFailure.set(restart); }

    public ObservableList<String> getEtiquetas() { return etiquetas; }

    public ObservableList<String> getArgumentos() { return argumentos; }

    public javafx.collections.ObservableMap<String, String> getEntorno() { return entorno; }

    public int getTimeoutSeconds() { return timeoutSeconds.get(); }
    public IntegerProperty timeoutSecondsProperty() { return timeoutSeconds; }
    public void setTimeoutSeconds(int seconds) { this.timeoutSeconds.set(Math.max(0, seconds)); }

    public int getScheduleMinutes() { return scheduleMinutes.get(); }
    public IntegerProperty scheduleMinutesProperty() { return scheduleMinutes; }
    public void setScheduleMinutes(int minutes) { this.scheduleMinutes.set(Math.max(0, minutes)); }

    public String getWorkingDirectory() { return workingDirectory.get(); }
    public StringProperty workingDirectoryProperty() { return workingDirectory; }
    public void setWorkingDirectory(String directory) { this.workingDirectory.set(directory == null ? "" : directory); }

    public String getIcono() { return icono.get(); }
    public StringProperty iconoProperty() { return icono; }
    public void setIcono(String ico) { this.icono.set(ico); }

    public Process getProcess() { return process; }
    public void setProcess(Process process) { this.process = process; }
}