package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** RF-021 (b). Por cuenta y tipo: saldo inicial + aportado − retirado = saldo neto al corte. */
public record ResumenAportacionesResponse(
        LocalDate desde,
        LocalDate hasta,
        LocalDate fechaCorte,
        List<CuentaAportaciones> cuentas
) {
    public record CuentaAportaciones(String numeroCuenta, String cedula, String socio, List<PorTipo> tipos,
                                     BigDecimal saldoInicial, BigDecimal aportado, BigDecimal retirado,
                                     BigDecimal saldoNeto, BigDecimal saldoActual, Boolean cuadraConSaldoActual) {}

    public record PorTipo(Integer idTipoAportacion, String tipo, BigDecimal saldoInicial, BigDecimal aportado,
                          BigDecimal retirado, BigDecimal saldoNeto) {}
}
