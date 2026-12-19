package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.grupo06.cajaahorro.model.EstadoSolicitud;
import com.grupo06.cajaahorro.model.FrecuenciaPago;
import com.grupo06.cajaahorro.model.SolicitudCredito;

public record SolicitudCreditoResponse(
        String numeroSolicitud,
        String cedula,
        String socio,
        BigDecimal montoSolicitado,
        Short numeroCuotas,
        FrecuenciaPago frecuencia,
        String destino,
        String cedulaGarante,
        String numeroCuentaGarantia,
        LocalDateTime fechaSolicitud,
        EstadoSolicitud estado,
        String dictamen,
        LocalDateTime fechaResolucion,
        String numeroCredito
) {
    public static SolicitudCreditoResponse desde(SolicitudCredito s, String numeroCredito) {
        return new SolicitudCreditoResponse(s.getNumeroSolicitud(), s.getSocio().getCedula(),
                s.getSocio().getNombres() + " " + s.getSocio().getApellidos(), s.getMontoSolicitado(),
                s.getNumeroCuotas(), s.getFrecuencia(), s.getDestino(),
                s.getGarante() == null ? null : s.getGarante().getCedula(),
                s.getCuentaGarantia() == null ? null : s.getCuentaGarantia().getNumeroCuenta(),
                s.getFechaSolicitud(), s.getEstado(), s.getDictamen(), s.getFechaResolucion(), numeroCredito);
    }
}
