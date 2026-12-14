package com.grupo06.cajaahorro.dto;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record FiltroLibroDiario(
        @NotNull(message = "Indique la fecha inicial")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        @Schema(description = "Primer día incluido", example = "2026-12-01")
        LocalDate desde,

        @NotNull(message = "Indique la fecha final")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        @Schema(description = "Último día incluido", example = "2026-12-31")
        LocalDate hasta,

        @Positive(message = "El identificador de la cuenta debe ser positivo")
        @Schema(description = "Mostrar solo las líneas de esta cuenta contable")
        Integer idCuentaContable,

        @Schema(description = "Tipo de asiento o movimiento. AUTOMATICO incluye depósitos y retiros.")
        Tipo tipo,

        @Schema(description = "Las descargas requieren permiso de exportación", defaultValue = "JSON")
        Formato formato
) {
    public FiltroLibroDiario {
        if (formato == null) formato = Formato.JSON;
    }

    public enum Tipo { AUTOMATICO, ADMINISTRATIVO, REVERSO, DEPOSITO, RETIRO }
    public enum Formato { JSON, PDF, XLSX }
}
