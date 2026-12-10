package com.grupo06.cajaahorro.exception;

/** Se lanza cuando se incumple una regla de la SRS (ej.: cédula duplicada). Responde HTTP 409. */
public class ReglaNegocioException extends RuntimeException {
    private final String campo;

    public ReglaNegocioException(String mensaje) {
        this(mensaje, null);
    }

    public ReglaNegocioException(String mensaje, String campo) {
        super(mensaje);
        this.campo = campo;
    }

    public String getCampo() {
        return campo;
    }
}
