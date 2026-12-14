package com.grupo06.cajaahorro.exception;

import org.springframework.http.HttpStatus;

import lombok.Getter;

@Getter
public class AccesoFinancieroException extends RuntimeException {
    private final HttpStatus estado;

    public AccesoFinancieroException(HttpStatus estado, String mensaje) {
        super(mensaje);
        this.estado = estado;
    }
}
