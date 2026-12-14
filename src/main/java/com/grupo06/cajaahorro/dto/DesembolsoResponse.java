package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.grupo06.cajaahorro.model.EstadoCredito;
import com.grupo06.cajaahorro.model.ModalidadEntrega;

/** Comprobante del desembolso. Con confirmar=false, numeroAsiento es null (solo resumen). */
public record DesembolsoResponse(
        String numeroCredito,
        String socio,
        BigDecimal monto,
        ModalidadEntrega modalidad,
        String numeroCuentaAhorro,
        LocalDate fechaDesembolso,
        LocalDate primerVencimiento,
        BigDecimal valorPrimeraCuota,
        EstadoCredito estado,
        Long numeroAsiento,
        String numeroComprobante
) {}
