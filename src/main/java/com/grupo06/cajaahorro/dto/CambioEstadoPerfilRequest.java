package com.grupo06.cajaahorro.dto;

import com.grupo06.cajaahorro.model.EstadoRegistro;

import jakarta.validation.constraints.NotNull;

public record CambioEstadoPerfilRequest(
        @NotNull(message = "El estado es obligatorio (ACTIVO o INACTIVO)")
        EstadoRegistro estado
) {}
