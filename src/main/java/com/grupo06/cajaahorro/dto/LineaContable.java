package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;

import com.grupo06.cajaahorro.dto.validacion.EnteroFinanciero;
import jakarta.validation.constraints.*;
import tools.jackson.databind.annotation.JsonDeserialize;

public record LineaContable(
        @NotNull(message = "Indique una cuenta contable")
        @Positive(message = "El identificador de cuenta debe ser positivo")
        @JsonDeserialize(using = EnteroFinanciero.class)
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
