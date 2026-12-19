package com.grupo06.cajaahorro.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.grupo06.cajaahorro.exception.ReglaNegocioException;

/** Transiciones de la Figura 5 del SDD para solicitud, crédito y cuota. */
class CreditoTest {

    static Credito aprobado(String monto, int cuotas, LocalDate base) {
        Credito c = new Credito();
        c.setMontoAprobado(new BigDecimal(monto));
        c.setSaldoCapital(new BigDecimal(monto));
        c.setTasaInteres(new BigDecimal("12"));
        c.setEstado(EstadoCredito.APROBADO);
        c.asignarTabla(TablaAmortizacion.frances(new BigDecimal(monto), new BigDecimal("12"), cuotas,
                FrecuenciaPago.MENSUAL, base));
        return c;
    }

    @Test
    void solicitudSeResuelveUnaSolaVezYConDictamen() {
        SolicitudCredito s = new SolicitudCredito();
        s.setEstado(EstadoSolicitud.PENDIENTE_EVALUACION);

        assertThatThrownBy(() -> s.resolver(EstadoSolicitud.APROBADO, 3, " ", LocalDateTime.now()))
                .hasMessageContaining("dictamen");
        s.resolver(EstadoSolicitud.RECHAZADO, 3, "Capacidad de pago insuficiente", LocalDateTime.now());
        assertThat(s.getEstado()).isEqualTo(EstadoSolicitud.RECHAZADO);
        assertThatThrownBy(() -> s.resolver(EstadoSolicitud.APROBADO, 3, "Cambio de opinión", LocalDateTime.now()))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("ya fue resuelta");
    }

    @Test
    void desembolsoPasaAVigenteFijaVencimientosYNoSeRepite() {
        Credito c = aprobado("300.00", 3, LocalDate.of(2026, 1, 1));
        c.desembolsar(ModalidadEntrega.EFECTIVO, null, 77L, LocalDate.of(2026, 3, 10), FrecuenciaPago.MENSUAL);

        assertThat(c.getEstado()).isEqualTo(EstadoCredito.VIGENTE);
        assertThat(c.getCuotas()).extracting(CuotaAmortizacion::getFechaVencimiento).containsExactly(
                LocalDate.of(2026, 4, 10), LocalDate.of(2026, 5, 10), LocalDate.of(2026, 6, 10));
        assertThatThrownBy(() -> c.desembolsar(ModalidadEntrega.EFECTIVO, null, 78L, LocalDate.now(),
                FrecuenciaPago.MENSUAL)).isInstanceOf(ReglaNegocioException.class);
    }

    @Test
    void creditoAprobadoNoSeCobra() {
        Credito c = aprobado("300.00", 3, LocalDate.of(2026, 1, 1));
        assertThatThrownBy(() -> c.aplicarPago(new BigDecimal("10.00"))).isInstanceOf(ReglaNegocioException.class);
    }

    @Test
    void cuotaAtrasadaVenceElCreditoYAlPagarlaVuelveAVigente() {
        Credito c = aprobado("300.00", 3, LocalDate.of(2026, 1, 1));
        c.desembolsar(ModalidadEntrega.EFECTIVO, null, 1L, LocalDate.of(2026, 1, 1), FrecuenciaPago.MENSUAL);

        c.evaluarMora(LocalDate.of(2026, 2, 5));
        assertThat(c.getEstado()).isEqualTo(EstadoCredito.VENCIDO);
        CuotaAmortizacion primera = c.cuotasPorCobrar().get(0);
        assertThat(primera.getEstado()).isEqualTo(EstadoCuota.VENCIDA);

        primera.pagar(LocalDate.of(2026, 2, 5), 4, new BigDecimal("0.01"), "REC-1", 2L);
        c.aplicarPago(primera.getCapital());
        assertThat(c.getEstado()).isEqualTo(EstadoCredito.VIGENTE);
        assertThat(c.cuotasPorCobrar()).hasSize(2);
    }

    @Test
    void pagarLaUltimaCuotaCancelaElCredito() {
        Credito c = aprobado("300.00", 3, LocalDate.of(2026, 1, 1));
        c.desembolsar(ModalidadEntrega.EFECTIVO, null, 1L, LocalDate.of(2026, 1, 1), FrecuenciaPago.MENSUAL);
        for (CuotaAmortizacion q : c.cuotasPorCobrar()) {
            q.pagar(q.getFechaVencimiento(), 0, BigDecimal.ZERO.setScale(2), "REC", 1L);
            c.aplicarPago(q.getCapital());
        }
        assertThat(c.getSaldoCapital()).isEqualByComparingTo("0.00");
        assertThat(c.getEstado()).isEqualTo(EstadoCredito.CANCELADO);
    }
}
