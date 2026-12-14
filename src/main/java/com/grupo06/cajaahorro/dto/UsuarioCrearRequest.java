package com.grupo06.cajaahorro.dto;

import com.grupo06.cajaahorro.dto.validacion.CedulaEcuatoriana;
import com.grupo06.cajaahorro.dto.validacion.PoliticaClave;

import jakarta.validation.constraints.*;

/** Datos para crear un usuario interno con su clave temporal (RF-001). */
public record UsuarioCrearRequest(
        @NotBlank(message = "Los nombres son obligatorios")
        @Size(max = 100, message = "Los nombres no pueden superar 100 caracteres")
        String nombres,

        @NotBlank(message = "La cédula es obligatoria")
        @CedulaEcuatoriana
        String cedula,

        @NotBlank(message = "El nombre de usuario es obligatorio")
        @Pattern(regexp = "^[A-Za-z0-9._-]{4,30}$",
                message = "El nombre de usuario debe tener de 4 a 30 caracteres: letras, números, punto, guion o guion bajo")
        String nombreUsuario,

        @NotBlank(message = "El correo es obligatorio")
        @Email(message = "El correo no tiene un formato válido")
        @Size(max = 100, message = "El correo no puede superar 100 caracteres")
        String correo,

        @NotNull(message = "El perfil es obligatorio")
        Integer idPerfil,

        @NotBlank(message = "La clave temporal es obligatoria")
        @Pattern(regexp = PoliticaClave.PATRON, message = PoliticaClave.MENSAJE)
        String claveTemporal
) {}
