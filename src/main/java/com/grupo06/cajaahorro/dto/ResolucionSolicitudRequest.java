package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;

import com.grupo06.cajaahorro.model.EstadoSolicitud;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

/** RF-014: decisión del Comité con dictamen obligatorio. La tasa es la vigente (TASA_ACTIVA). */
public record ResolucionSolicitudRequest(
        @NotNull(message = "Indique la decisión: APROBADO o RECHAZADO")
        EstadoSolicitud decision,

        @NotBlank(message = "El dictamen es obligatorio")
        @Size(min = 10, max = 500, message = "El dictamen debe tener entre 10 y 500 caracteres")
        String dictamen,

        @Schema(description = "Monto aprobado (opcional, no mayor al solicitado). Si se omite se aprueba lo solicitado.")
        @Positive(message = "El monto aprobado debe ser mayor que cero")
        @Digits(integer = 10, fraction = 2, message = "El monto admite hasta 10 enteros y 2 decimales")
        BigDecimal montoAprobado
) {}
