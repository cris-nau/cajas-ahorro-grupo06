package com.grupo06.cajaahorro.dto;

import com.grupo06.cajaahorro.dto.validacion.ConfirmacionExplicita;
import com.grupo06.cajaahorro.dto.validacion.EnteroFinanciero;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.annotation.JsonDeserialize;

/** RF-017: se cobran las siguientes N cuotas en orden cronológico. */
public record PagoCuotasRequest(
        @Schema(description = "Cuántas cuotas se pagan, empezando por la más antigua pendiente")
        @NotNull(message = "Indique cuántas cuotas paga")
        @Min(value = 1, message = "Debe pagar al menos una cuota")
        @Max(value = 360, message = "Se admiten hasta 360 cuotas")
        @JsonDeserialize(using = EnteroFinanciero.class)
        Integer cuotas,

        @Schema(description = "false devuelve el valor a cobrar sin guardar. true registra el pago.")
        @NotNull(message = "Indique si confirma la operación")
        @JsonDeserialize(using = ConfirmacionExplicita.class)
        Boolean confirmar
) {}
