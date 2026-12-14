package com.grupo06.cajaahorro.dto;

import com.grupo06.cajaahorro.model.EstadoRegistro;

import jakarta.validation.constraints.NotNull;

/** Activar o inactivar cuentas contables y tipos de aportación. */
public record CambioEstadoRegistroRequest(
        @NotNull(message = "El estado es obligatorio (ACTIVO o INACTIVO)")
        EstadoRegistro estado
) {}
