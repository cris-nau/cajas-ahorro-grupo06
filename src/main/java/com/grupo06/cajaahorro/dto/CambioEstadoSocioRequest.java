package com.grupo06.cajaahorro.dto;

import com.grupo06.cajaahorro.model.EstadoSocio;

import jakarta.validation.constraints.NotNull;

public record CambioEstadoSocioRequest(
        @NotNull(message = "El estado es obligatorio (ACTIVO o INACTIVO)")
        EstadoSocio estado
) {}
