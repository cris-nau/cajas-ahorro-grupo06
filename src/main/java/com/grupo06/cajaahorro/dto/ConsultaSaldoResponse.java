package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.grupo06.cajaahorro.model.TipoMovimiento;

import io.swagger.v3.oas.annotations.media.ArraySchema;

public record ConsultaSaldoResponse(
        BigDecimal saldo,
        @ArraySchema(maxItems = 3) List<MovimientoResumido> movimientos
) {
    public record MovimientoResumido(
            LocalDateTime fechaHora,
            TipoMovimiento tipo,
            BigDecimal monto,
            BigDecimal saldoPosterior
    ) {}
}
