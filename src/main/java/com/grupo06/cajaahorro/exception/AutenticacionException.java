package com.grupo06.cajaahorro.exception;

import org.springframework.http.HttpStatus;

/**
 * Fallos de inicio de sesión o de identidad: 401 (credenciales), 403 (usuario inactivo)
 * o 423 (bloqueado por intentos fallidos, RNF-SEG-01).
 */
public class AutenticacionException extends RuntimeException {
    private final HttpStatus estado;

    public AutenticacionException(HttpStatus estado, String mensaje) {
        super(mensaje);
        this.estado = estado;
    }

    public HttpStatus getEstado() {
        return estado;
    }
}
