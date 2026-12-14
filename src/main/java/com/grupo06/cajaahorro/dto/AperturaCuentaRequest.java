package com.grupo06.cajaahorro.dto;

import com.grupo06.cajaahorro.model.TipoCuenta;

import jakarta.validation.constraints.NotNull;

/** Datos para abrir una cuenta (RF-006). */
public record AperturaCuentaRequest(
        @NotNull(message = "El socio es obligatorio")
        Integer idSocio,

        @NotNull(message = "El tipo de cuenta es obligatorio (AHORRO_VISTA o APORTACION)")
        TipoCuenta tipoCuenta
) {}
