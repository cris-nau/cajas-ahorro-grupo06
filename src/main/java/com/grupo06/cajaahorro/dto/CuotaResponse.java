package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.grupo06.cajaahorro.model.CuotaAmortizacion;
import com.grupo06.cajaahorro.model.EstadoCuota;

public record CuotaResponse(
        Short numeroCuota,
        LocalDate fechaVencimiento,
        BigDecimal capital,
        BigDecimal interes,
        BigDecimal totalCuota,
        BigDecimal saldoCapital,
        EstadoCuota estado,
        LocalDate fechaPago,
        Short diasMora,
        BigDecimal valorMora,
        String numeroRecibo
) {
    public static CuotaResponse desde(CuotaAmortizacion c) {
        return new CuotaResponse(c.getNumeroCuota(), c.getFechaVencimiento(), c.getCapital(), c.getInteres(),
                c.getTotalCuota(), c.getSaldoCapital(), c.getEstado(), c.getFechaPago(), c.getDiasMora(),
                c.getValorMora(), c.getNumeroRecibo());
    }
}
