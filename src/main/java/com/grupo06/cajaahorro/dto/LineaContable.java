package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.*;

public record LineaContable(
        @NotNull(message = "Indique una cuenta contable")
        @Positive(message = "El identificador de cuenta debe ser positivo")
        Integer idCuentaContable,

        @NotNull(message = "Indique el Debe o escriba cero")
        @PositiveOrZero(message = "El Debe no puede ser negativo")
        @Digits(integer = 10, fraction = 2, message = "El Debe admite hasta 10 enteros y 2 decimales")
        BigDecimal debe,

        @NotNull(message = "Indique el Haber o escriba cero")
        @PositiveOrZero(message = "El Haber no puede ser negativo")
        @Digits(integer = 10, fraction = 2, message = "El Haber admite hasta 10 enteros y 2 decimales")
        BigDecimal haber
) {}
