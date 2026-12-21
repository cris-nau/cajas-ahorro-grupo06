package com.grupo06.cajaahorro.dto;

import java.time.Instant;

/** Credencial del canal web del socio (RF-012, RNF-SEG-05). El token se entrega una sola vez. */
public record CredencialSocioResponse(Integer idSocio, String cedula, String token, Instant expiraEn) {}
