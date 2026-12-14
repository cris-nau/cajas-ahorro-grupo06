package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.grupo06.cajaahorro.model.TipoCuenta;
import com.grupo06.cajaahorro.model.TipoMovimiento;

public record MovimientoResponse(
        String socio, String numeroCuenta, TipoCuenta tipoCuenta, TipoMovimiento operacion,
        BigDecimal monto, BigDecimal saldoPosterior, String concepto, Integer idTipoAportacion, String periodo,
        LocalDateTime fechaHora, String numeroComprobante, Long numeroAsiento
) {}
