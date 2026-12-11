package com.grupo06.cajaahorro.exception;

import java.time.LocalDateTime;
import java.util.Map;

/** Formato único de respuesta de error para toda la API. */
public record ErrorResponse(
        LocalDateTime fecha,
        int estado,
        String error,
        Map<String, String> campos
) {
    public static ErrorResponse of(int estado, String error, Map<String, String> campos) {
        return new ErrorResponse(LocalDateTime.now(), estado, error, campos);
    }
}
