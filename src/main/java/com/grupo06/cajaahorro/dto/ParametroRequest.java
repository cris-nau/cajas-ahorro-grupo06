package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.grupo06.cajaahorro.model.CodigoParametro;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

/**
 * Nuevo valor de un parámetro (RF-004). Si no se indica fecha de vigencia, rige desde hoy.
 * No se aceptan fechas pasadas: las operaciones ya hechas conservan el valor con el que se hicieron.
 */
public record ParametroRequest(
        @NotNull(message = "El código del parámetro es obligatorio")
        CodigoParametro codigo,

        @NotNull(message = "El valor es obligatorio")
        @Digits(integer = 8, fraction = 4, message = "El valor admite hasta 8 enteros y 4 decimales")
        BigDecimal valor,

        LocalDate fechaVigencia
) {}
