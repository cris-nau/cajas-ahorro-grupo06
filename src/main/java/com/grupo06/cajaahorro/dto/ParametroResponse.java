package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.grupo06.cajaahorro.model.Parametro;

/** Una versión de un parámetro. */
public record ParametroResponse(
        Integer idParametro,
        String codigo,
        String nombre,
        BigDecimal valor,
        LocalDate fechaVigencia,
        Integer idUsuario
) {
    public static ParametroResponse desde(Parametro p) {
        return new ParametroResponse(p.getIdParametro(), p.getCodigo(), p.getNombre(), p.getValor(),
                p.getFechaVigencia(), p.getIdUsuario());
    }
}
