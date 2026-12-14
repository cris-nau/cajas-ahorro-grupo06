package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.grupo06.cajaahorro.model.CodigoParametro;

/**
 * Valor de un parámetro en una fecha, con el próximo cambio programado si existe.
 * valor es null si el parámetro todavía no se ha configurado.
 */
public record ParametroVigenteResponse(
        CodigoParametro codigo,
        String nombre,
        CodigoParametro.Unidad unidad,
        BigDecimal valor,
        LocalDate vigenteDesde,
        BigDecimal proximoValor,
        LocalDate proximoDesde
) {}
