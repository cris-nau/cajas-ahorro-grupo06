package com.grupo06.cajaahorro.dto;

import java.util.Map;
import java.util.Set;

import com.grupo06.cajaahorro.model.Accion;
import com.grupo06.cajaahorro.model.Modulo;

import jakarta.validation.constraints.*;

/**
 * Perfil con su matriz de permisos (RF-002). Ejemplo de permisos:
 * {"SOCIOS": ["CONSULTAR", "REGISTRAR"], "REPORTES": ["CONSULTAR"]}
 */
public record PerfilRequest(
        @NotBlank(message = "El nombre del perfil es obligatorio")
        @Pattern(regexp = "^[\\p{L}_ ]{3,50}$", message = "El nombre debe tener de 3 a 50 letras (se admiten tildes y ñ)")
        String nombre,

        @Size(max = 200, message = "La descripción no puede superar 200 caracteres")
        String descripcion,

        @NotEmpty(message = "Debe asignar al menos un permiso")
        Map<Modulo, Set<Accion>> permisos
) {}
