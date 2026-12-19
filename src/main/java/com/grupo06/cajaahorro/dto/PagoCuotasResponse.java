package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.grupo06.cajaahorro.model.EstadoCredito;

/** Recibo del pago. Con confirmar=false, numeroRecibo y numeroAsiento son null (solo resumen). */
public record PagoCuotasResponse(
        String numeroCredito,
        String socio,
        LocalDate fechaPago,
        List<Detalle> cuotas,
        BigDecimal totalCapital,
        BigDecimal totalInteres,
        BigDecimal totalMora,
        BigDecimal totalPagado,
        BigDecimal saldoCapital,
        EstadoCredito estado,
        String numeroRecibo,
        Long numeroAsiento
) {
    public record Detalle(Short numeroCuota, LocalDate fechaVencimiento, BigDecimal capital, BigDecimal interes,
                          int diasMora, BigDecimal mora, BigDecimal total) {}
}
