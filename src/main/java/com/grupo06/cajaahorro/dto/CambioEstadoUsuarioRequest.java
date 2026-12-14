package com.grupo06.cajaahorro.dto;

import com.grupo06.cajaahorro.model.EstadoUsuario;

import jakarta.validation.constraints.NotNull;

public record CambioEstadoUsuarioRequest(
        @NotNull(message = "El estado es obligatorio (ACTIVO, INACTIVO o BLOQUEADO)")
        EstadoUsuario estado
) {}
