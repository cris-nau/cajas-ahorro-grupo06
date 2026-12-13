package com.grupo06.cajaahorro.dto;

import java.time.LocalDate;

import com.grupo06.cajaahorro.dto.validacion.CedulaEcuatoriana;

import jakarta.validation.constraints.*;

/** Datos para registrar o editar un socio (RF-005). */
public record SocioRequest(
        @NotBlank(message = "La cédula es obligatoria")
        @CedulaEcuatoriana
        String cedula,

        @NotBlank(message = "Los nombres son obligatorios")
        @Size(max = 100, message = "Los nombres no pueden superar 100 caracteres")
        String nombres,

        @NotBlank(message = "Los apellidos son obligatorios")
        @Size(max = 100, message = "Los apellidos no pueden superar 100 caracteres")
        String apellidos,

        @NotNull(message = "La fecha de nacimiento es obligatoria")
        @Past(message = "La fecha de nacimiento debe ser anterior a hoy")
        LocalDate fechaNacimiento,

        @NotBlank(message = "La dirección es obligatoria")
        @Size(max = 200, message = "La dirección no puede superar 200 caracteres")
        String direccion,

        @NotBlank(message = "El teléfono es obligatorio")
        @Pattern(regexp = "\\d{7,15}", message = "El teléfono debe tener entre 7 y 15 dígitos")
        String telefono,

        @NotBlank(message = "El correo es obligatorio")
        @Email(message = "El correo no tiene un formato válido")
        @Size(max = 100, message = "El correo no puede superar 100 caracteres")
        String correo,

        /** Opcional: solo para menores de edad. */
        Integer idRepresentante
) {}
