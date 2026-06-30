package com.open.ScriptManager.models;

import javafx.beans.property.*;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

public class Script {
    private final StringProperty titulo;
    private final StringProperty descripcion;
    private final StringProperty comando;
    private final BooleanProperty enEjecucion;
    private final LongProperty pid;
    private final StringProperty logFilePath;

    private final BooleanProperty favorito;
    private final BooleanProperty autoInicio;
    private final ObservableList<String> etiquetas;
    
    private final StringProperty icono;

    private Process process;

    public Script(String titulo, String descripcion, String comando) {
        this.titulo = new SimpleStringProperty(titulo);
        this.descripcion = new SimpleStringProperty(descripcion);
        this.comando = new SimpleStringProperty(comando);
        this.enEjecucion = new SimpleBooleanProperty(false);
        this.pid = new SimpleLongProperty(-1);
        this.logFilePath = new SimpleStringProperty("");

        this.favorito = new SimpleBooleanProperty(false);
        this.autoInicio = new SimpleBooleanProperty(false);
        this.etiquetas = FXCollections.observableArrayList();
        this.icono = new SimpleStringProperty("");
    }

    public String getTitulo() { return titulo.get(); }
    public StringProperty tituloProperty() { return titulo; }

    public String getDescripcion() { return descripcion.get(); }
    public StringProperty descripcionProperty() { return descripcion; }

    public String getComando() { return comando.get(); }
    public StringProperty comandoProperty() { return comando; }

    public boolean isEnEjecucion() { return enEjecucion.get(); }
    public BooleanProperty enEjecucionProperty() { return enEjecucion; }
    public void setEnEjecucion(boolean estado) { this.enEjecucion.set(estado); }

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

    public ObservableList<String> getEtiquetas() { return etiquetas; }

    public String getIcono() { return icono.get(); }
    public StringProperty iconoProperty() { return icono; }
    public void setIcono(String ico) { this.icono.set(ico); }

    public Process getProcess() { return process; }
    public void setProcess(Process process) { this.process = process; }
}