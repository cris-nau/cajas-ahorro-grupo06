package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;

import com.grupo06.cajaahorro.dto.validacion.CedulaEcuatoriana;
import com.grupo06.cajaahorro.dto.validacion.EnteroFinanciero;
import com.grupo06.cajaahorro.model.FrecuenciaPago;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import tools.jackson.databind.annotation.JsonDeserialize;

/** RF-013: datos de la solicitud de crédito que registra el cajero u oficial. */
public record SolicitudCreditoRequest(
        @NotBlank(message = "Indique la cédula del socio")
        @CedulaEcuatoriana
        String cedula,

        @NotNull(message = "Indique el monto solicitado en USD")
        @Positive(message = "El monto debe ser mayor que cero")
        @Digits(integer = 10, fraction = 2, message = "El monto admite hasta 10 enteros y 2 decimales")
        BigDecimal monto,

        @NotNull(message = "Indique el número de cuotas")
        @Min(value = 1, message = "Debe haber al menos una cuota")
        @Max(value = 360, message = "Se admiten hasta 360 cuotas")
        @JsonDeserialize(using = EnteroFinanciero.class)
        Integer numeroCuotas,

        @NotNull(message = "Indique la frecuencia de pago: MENSUAL, QUINCENAL o SEMANAL")
        FrecuenciaPago frecuencia,

        @NotBlank(message = "Indique el destino del crédito")
        @Size(max = 200, message = "El destino admite hasta 200 caracteres")
        String destino,

        @Schema(description = "Cédula del socio garante (opcional)")
        @CedulaEcuatoriana
        String cedulaGarante,

        @Schema(description = "Número de la cuenta que respalda el crédito (opcional): del solicitante o del garante")
        @Size(max = 20, message = "El número de cuenta admite hasta 20 caracteres")
        String numeroCuentaGarantia
) {}
