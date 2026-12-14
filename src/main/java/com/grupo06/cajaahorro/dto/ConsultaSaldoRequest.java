package com.grupo06.cajaahorro.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ConsultaSaldoRequest(
        @NotNull(message = "La cédula es obligatoria")
        @Pattern(regexp = "[0-9]{10}", message = "La cédula debe tener diez dígitos")
        String cedula,

        @NotBlank(message = "El número de cuenta es obligatorio")
        @Size(max = 20, message = "El número de cuenta no puede exceder 20 caracteres")
        String numeroCuenta
) {}
