package com.grupo06.cajaahorro.dto;

import com.grupo06.cajaahorro.dto.validacion.PoliticaClave;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** El usuario cambia su propia clave, por ejemplo la temporal que le asignó el administrador. */
public record CambioClaveRequest(
        @NotBlank(message = "La clave actual es obligatoria")
        String claveActual,

        @NotBlank(message = "La clave nueva es obligatoria")
        @Pattern(regexp = PoliticaClave.PATRON, message = PoliticaClave.MENSAJE)
        String claveNueva
) {}
