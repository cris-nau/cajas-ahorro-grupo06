package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;

import com.grupo06.cajaahorro.model.CategoriaAportacion;
import com.grupo06.cajaahorro.model.Periodicidad;

import jakarta.validation.constraints.*;

/** Tipo de aportación (RF-007). Si esMontoFijo es true, montoMinimo es el valor exacto a aportar. */
public record TipoAportacionRequest(
        @NotBlank(message = "El nombre es obligatorio")
        @Size(max = 60, message = "El nombre no puede superar 60 caracteres")
        String nombre,

        @NotNull(message = "La categoría es obligatoria (INGRESO, ORDINARIA o EXTRAORDINARIA)")
        CategoriaAportacion categoria,

        @NotNull(message = "La periodicidad es obligatoria")
        Periodicidad periodicidad,

        @NotNull(message = "El monto mínimo es obligatorio")
        @PositiveOrZero(message = "El monto mínimo no puede ser negativo")
        @Digits(integer = 10, fraction = 2, message = "El monto admite hasta 2 decimales")
        BigDecimal montoMinimo,

        @NotNull(message = "Indique si el monto es fijo")
        Boolean esMontoFijo,

        @NotNull(message = "Indique si el tipo permite retiros")
        Boolean permiteRetiro,

        @NotNull(message = "La cuenta contable es obligatoria")
        Integer idCuentaContable
) {}
