package com.grupo06.cajaahorro.dto;

import java.time.Instant;
import java.util.Set;

/** Token JWT para enviar en la cabecera Authorization: Bearer {token}. */
public record LoginResponse(
        String token,
        String tipo,
        Instant expiraEn,
        Integer idUsuario,
        String nombreUsuario,
        String perfil,
        Set<String> permisos
) {}
