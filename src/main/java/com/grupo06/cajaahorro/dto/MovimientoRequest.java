package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;

import com.grupo06.cajaahorro.dto.validacion.ConfirmacionExplicita;
import com.grupo06.cajaahorro.dto.validacion.EnteroFinanciero;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import tools.jackson.databind.annotation.JsonDeserialize;

public record MovimientoRequest(
        @NotBlank(message = "Indique el número de cuenta")
        @Size(max = 20, message = "El número de cuenta admite hasta 20 caracteres")
        String numeroCuenta,

        @NotNull(message = "Indique el monto en USD")
        @Positive(message = "El monto debe ser mayor que cero")
        @Digits(integer = 10, fraction = 2, message = "El monto admite hasta 10 enteros y 2 decimales")
        BigDecimal monto,

        @Schema(description = "Concepto del depósito, respaldo del retiro de ahorro o motivo del retiro de aportes")
        @Size(max = 200, message = "El concepto admite hasta 200 caracteres")
        String concepto,

        @Positive(message = "Indique un identificador de tipo positivo")
        @JsonDeserialize(using = EnteroFinanciero.class)
        Integer idTipoAportacion,

        @Pattern(regexp = "[0-9]{4}-(0[1-9]|1[0-2])", message = "Indique el período en formato AAAA-MM")
        String periodo,

        @Schema(description = "false devuelve el resumen sin guardar. true revalida y confirma.")
        @NotNull(message = "Indique si confirma la operación")
        @JsonDeserialize(using = ConfirmacionExplicita.class)
        Boolean confirmar
) {}
