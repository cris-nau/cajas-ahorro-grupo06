package com.grupo06.cajaahorro.dto;

import com.grupo06.cajaahorro.model.EstadoCuenta;

import jakarta.validation.constraints.NotNull;

public record CambioEstadoCuentaRequest(
        @NotNull(message = "El estado es obligatorio (ACTIVA, BLOQUEADA o CERRADA)")
        EstadoCuenta estado
) {}
