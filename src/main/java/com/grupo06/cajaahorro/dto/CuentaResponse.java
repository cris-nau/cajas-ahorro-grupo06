package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.grupo06.cajaahorro.model.Cuenta;
import com.grupo06.cajaahorro.model.EstadoCuenta;
import com.grupo06.cajaahorro.model.TipoCuenta;

public record CuentaResponse(
        Integer idCuenta,
        Integer idSocio,
        String numeroCuenta,
        TipoCuenta tipoCuenta,
        LocalDate fechaApertura,
        BigDecimal saldo,
        BigDecimal saldoPignorado,
        EstadoCuenta estado
) {
    public static CuentaResponse desde(Cuenta c) {
        return new CuentaResponse(
                c.getIdCuenta(), c.getSocio().getIdSocio(), c.getNumeroCuenta(), c.getTipoCuenta(),
                c.getFechaApertura(), c.getSaldo(), c.getSaldoPignorado(), c.getEstado());
    }
}
