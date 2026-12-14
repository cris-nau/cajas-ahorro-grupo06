package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.grupo06.cajaahorro.model.Credito;
import com.grupo06.cajaahorro.model.EstadoCredito;
import com.grupo06.cajaahorro.model.FrecuenciaPago;
import com.grupo06.cajaahorro.model.ModalidadEntrega;

public record CreditoResponse(
        String numeroCredito,
        String numeroSolicitud,
        String cedula,
        String socio,
        BigDecimal montoAprobado,
        BigDecimal tasaInteres,
        Short numeroCuotas,
        FrecuenciaPago frecuencia,
        LocalDate fechaBase,
        ModalidadEntrega modalidadEntrega,
        String numeroCuentaDesembolso,
        LocalDate fechaDesembolso,
        BigDecimal saldoCapital,
        EstadoCredito estado,
        List<CuotaResponse> cuotas
) {
    public static CreditoResponse desde(Credito c, boolean conCuotas) {
        var s = c.getSolicitud();
        return new CreditoResponse(c.getNumeroCredito(), s.getNumeroSolicitud(), s.getSocio().getCedula(),
                s.getSocio().getNombres() + " " + s.getSocio().getApellidos(), c.getMontoAprobado(),
                c.getTasaInteres(), s.getNumeroCuotas(), s.getFrecuencia(), c.getFechaBase(), c.getModalidadEntrega(),
                c.getCuentaDesembolso() == null ? null : c.getCuentaDesembolso().getNumeroCuenta(),
                c.getFechaDesembolso(), c.getSaldoCapital(), c.getEstado(),
                conCuotas ? c.getCuotas().stream().map(CuotaResponse::desde).toList() : null);
    }
}
