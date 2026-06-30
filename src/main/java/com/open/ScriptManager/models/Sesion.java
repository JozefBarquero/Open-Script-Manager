package com.open.ScriptManager.models;

public class Sesion {
    private static Sesion instanciaUnica;

    private String terminal;

    public Sesion(String terminal) {
        this.terminal = terminal;
    }

    public static void setInstancia(Sesion sesion) {
        instanciaUnica = sesion;
    }

    public static Sesion getInstancia() {
        return instanciaUnica;
    }

    public String getTerminal() {
        return terminal;
    }
}