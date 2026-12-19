package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;
import java.util.List;

import com.grupo06.cajaahorro.model.EstadoCredito;
import com.grupo06.cajaahorro.model.EstadoCuenta;
import com.grupo06.cajaahorro.model.TipoCuenta;

/** RF-014: lo que el Comité ve antes de resolver: saldos de ahorro y aportación e historial previo. */
public record EvaluacionSolicitudResponse(
        SolicitudCreditoResponse solicitud,
        BigDecimal tasaVigente,
        BigDecimal totalAhorros,
        BigDecimal totalAportaciones,
        List<CuentaSocio> cuentas,
        List<CreditoPrevio> historialCreditos
) {
    public record CuentaSocio(String numeroCuenta, TipoCuenta tipo, BigDecimal saldo, BigDecimal saldoPignorado,
                              EstadoCuenta estado) {}

    public record CreditoPrevio(String numeroCredito, BigDecimal montoAprobado, BigDecimal saldoCapital,
                                EstadoCredito estado) {}
}
