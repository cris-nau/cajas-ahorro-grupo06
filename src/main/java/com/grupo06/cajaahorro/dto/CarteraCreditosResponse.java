package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.grupo06.cajaahorro.repository.ReporteRepository.FilaCartera;

/**
 * RF-022. Por crédito: capital pendiente + intereses pendientes = valor total de cuotas pendientes.
 * La cartera vencida es el capital de las cuotas impagas con vencimiento anterior al corte.
 */
public record CarteraCreditosResponse(
        LocalDate desde,
        LocalDate hasta,
        LocalDate fechaCorte,
        String estado,
        BigDecimal tasaMora,
        List<FilaCartera> creditos,
        Totales totales
) {
    public record Totales(int creditos, BigDecimal montoOtorgado, BigDecimal capitalPendiente,
                          BigDecimal interesesPendientes, BigDecimal totalCuotasPendientes,
                          BigDecimal carteraVencida, BigDecimal moraDevengada) {}
}
