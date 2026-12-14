package com.grupo06.cajaahorro.dto;

import com.grupo06.cajaahorro.dto.validacion.PoliticaClave;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** El administrador asigna una clave temporal (RF-001). */
public record RestablecerClaveRequest(
        @NotBlank(message = "La clave temporal es obligatoria")
        @Pattern(regexp = PoliticaClave.PATRON, message = PoliticaClave.MENSAJE)
        String claveTemporal
) {}
