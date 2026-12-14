package com.grupo06.cajaahorro.dto;

import java.util.Set;

/** Datos del usuario autenticado según su token. */
public record SesionResponse(Integer idUsuario, String nombreUsuario, String perfil, Set<String> permisos) {}
