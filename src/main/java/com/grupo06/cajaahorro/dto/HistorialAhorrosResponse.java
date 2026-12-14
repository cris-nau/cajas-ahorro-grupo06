package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * RF-021 (a). Por cada cuenta: saldo inicial + ingresos − egresos = saldo histórico al corte.
 * Si el período incluye hoy, saldoActual y cuadraConSaldoActual permiten comprobarlo con la cuenta.
 */
public record HistorialAhorrosResponse(
        LocalDate desde,
        LocalDate hasta,
        LocalDate fechaCorte,
        List<CuentaHistorial> cuentas
) {
    public record CuentaHistorial(String numeroCuenta, String cedula, String socio, BigDecimal saldoInicial,
                                  BigDecimal totalIngresos, BigDecimal totalEgresos, BigDecimal saldoCorte,
                                  BigDecimal saldoActual, Boolean cuadraConSaldoActual, List<Linea> movimientos) {}

    public record Linea(LocalDateTime fechaHora, String comprobante, String tipo, BigDecimal monto,
                        BigDecimal saldoPosterior, String concepto) {}
}
