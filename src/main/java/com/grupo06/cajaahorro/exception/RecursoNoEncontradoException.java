package com.grupo06.cajaahorro.exception;

/** Se lanza cuando un registro buscado no existe. Responde HTTP 404. */
public class RecursoNoEncontradoException extends RuntimeException {
    public RecursoNoEncontradoException(String mensaje) {
        super(mensaje);
    }
}
