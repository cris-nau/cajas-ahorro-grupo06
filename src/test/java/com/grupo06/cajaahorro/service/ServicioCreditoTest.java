package com.grupo06.cajaahorro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.grupo06.cajaahorro.dto.*;
import com.grupo06.cajaahorro.exception.AccesoFinancieroException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.*;
import com.grupo06.cajaahorro.repository.CreditoRepository;
import com.grupo06.cajaahorro.repository.CuentaRepository;
import com.grupo06.cajaahorro.repository.MovimientoRepository;
import com.grupo06.cajaahorro.repository.SocioRepository;

/**
 * RF-013 a RF-017 con repositorios y servicios simulados: reglas del Comité, topes de RF-004,
 * desembolso único, cobro cronológico con mora y asientos cuadrados enviados a ServicioContable.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ServicioCreditoTest {

    private static final String CEDULA = "0102030405";

    @Mock CreditoRepository creditos;
    @Mock SocioRepository socios;
    @Mock CuentaRepository cuentas;
    @Mock MovimientoRepository movimientos;
    @Mock ParametroService parametros;
    @Mock ServicioContable contable;
    @Mock ConfiguracionCredito configuracion;
    @Mock BitacoraService bitacora;
    @Mock UsuarioActual usuario;

    ServicioCredito servicio;
    Socio socio;

    @BeforeEach
    void preparar() {
        servicio = new ServicioCredito(creditos, socios, cuentas, movimientos, parametros, contable, configuracion,
                bitacora, usuario);
        socio = new Socio();
        socio.setIdSocio(1);
        socio.setCedula(CEDULA);
        socio.setNombres("Ana");
        socio.setApellidos("Pérez");
        socio.setEstado(EstadoSocio.ACTIVO);
        when(socios.findByCedula(CEDULA)).thenReturn(Optional.of(socio));
        when(usuario.id()).thenReturn(2);
        when(parametros.valorVigente(eq(CodigoParametro.MONTO_MAXIMO_CREDITO), any())).thenReturn(new BigDecimal("5000"));
        when(parametros.valorVigente(eq(CodigoParametro.PLAZO_MAXIMO_CREDITO), any())).thenReturn(new BigDecimal("36"));
        when(parametros.valorVigente(eq(CodigoParametro.TASA_ACTIVA), any())).thenReturn(new BigDecimal("15.0000"));
        when(parametros.valorVigente(eq(CodigoParametro.TASA_MORA), any())).thenReturn(new BigDecimal("3.0000"));
        when(creditos.reservarIdSolicitud()).thenReturn(7);
        when(creditos.reservarIdCredito()).thenReturn(9);
        when(configuracion.cuentas()).thenReturn(new ConfiguracionCredito.Cuentas(1, 5, 7, 18, 18));
    }

    private SolicitudCreditoRequest solicitud(String monto, int cuotas) {
        return new SolicitudCreditoRequest(CEDULA, new BigDecimal(monto), cuotas, FrecuenciaPago.MENSUAL,
                "Capital de trabajo", null, null);
    }

    private SolicitudCredito pendiente() {
        SolicitudCredito s = new SolicitudCredito();
        s.setIdSolicitud(7);
        s.setNumeroSolicitud("SOL-2026-000007");
        s.setSocio(socio);
        s.setIdUsuarioRegistra(2);
        s.setMontoSolicitado(new BigDecimal("1200.00"));
        s.setNumeroCuotas((short) 12);
        s.setFrecuencia(FrecuenciaPago.MENSUAL);
        s.setDestino("x");
        s.setFechaSolicitud(LocalDateTime.now());
        s.setEstado(EstadoSolicitud.PENDIENTE_EVALUACION);
        return s;
    }

    private Credito vigente(LocalDate desembolso) {
        SolicitudCredito s = pendiente();
        s.setNumeroCuotas((short) 3);
        s.setEstado(EstadoSolicitud.APROBADO);
        Credito c = new Credito();
        c.setIdCredito(9);
        c.setNumeroCredito("CRE-2026-000009");
        c.setSolicitud(s);
        c.setMontoAprobado(new BigDecimal("300.00"));
        c.setSaldoCapital(new BigDecimal("300.00"));
        c.setTasaInteres(new BigDecimal("12"));
        c.setEstado(EstadoCredito.APROBADO);
        c.asignarTabla(TablaAmortizacion.frances(new BigDecimal("300.00"), new BigDecimal("12"), 3,
                FrecuenciaPago.MENSUAL, desembolso));
        c.desembolsar(ModalidadEntrega.EFECTIVO, null, 50L, desembolso, FrecuenciaPago.MENSUAL);
        return c;
    }

    private AsientoContable asiento(long numero) {
        AsientoContable a = mock(AsientoContable.class);
        when(a.getIdAsiento()).thenReturn(numero);
        when(a.getNumeroAsiento()).thenReturn(numero);
        return a;
    }

    // ---------------------------------------------------------------- RF-013

    @Test
    void registraSolicitudPendienteSinTocarCarteraNiDiario() {
        SolicitudCreditoResponse r = servicio.registrarSolicitud(solicitud("1000.00", 12));

        assertThat(r.estado()).isEqualTo(EstadoSolicitud.PENDIENTE_EVALUACION);
        assertThat(r.numeroSolicitud()).isEqualTo("SOL-" + LocalDate.now().getYear() + "-000007");
        verify(creditos).insertar(any(SolicitudCredito.class));
        verifyNoInteractions(contable);
        verify(creditos, never()).reservarIdCredito();
    }

    @Test
    void rechazaMontoOPlazoFueraDeParametro() {
        assertThatThrownBy(() -> servicio.registrarSolicitud(solicitud("5000.01", 12)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("monto supera");
        assertThatThrownBy(() -> servicio.registrarSolicitud(solicitud("1000.00", 37)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("plazo supera");
        verify(creditos, never()).insertar(any());
    }

    @Test
    void rechazaSocioInactivoOConSolicitudPendiente() {
        when(creditos.tieneSolicitudPendiente(1)).thenReturn(true);
        assertThatThrownBy(() -> servicio.registrarSolicitud(solicitud("1000.00", 12)))
                .hasMessageContaining("pendiente");
        socio.setEstado(EstadoSocio.INACTIVO);
        assertThatThrownBy(() -> servicio.registrarSolicitud(solicitud("1000.00", 12)))
                .hasMessageContaining("activo");
    }

    // ---------------------------------------------------------------- RF-014 y RF-015

    @Test
    void soloElComiteResuelve() {
        when(usuario.tienePermiso("CREDITOS:APROBAR")).thenReturn(false);
        assertThatThrownBy(() -> servicio.resolver("SOL-2026-000007",
                new ResolucionSolicitudRequest(EstadoSolicitud.APROBADO, "Cumple requisitos", null)))
                .isInstanceOf(AccesoFinancieroException.class);
    }

    @Test
    void aprobarCreaElCreditoConTasaVigenteYTablaCuadrada() {
        when(usuario.tienePermiso("CREDITOS:APROBAR")).thenReturn(true);
        when(usuario.id()).thenReturn(3);
        when(creditos.solicitud("SOL-2026-000007", true)).thenReturn(Optional.of(pendiente()));

        SolicitudCreditoResponse r = servicio.resolver("SOL-2026-000007",
                new ResolucionSolicitudRequest(EstadoSolicitud.APROBADO, "Cumple capacidad de pago", null));

        ArgumentCaptor<Object> guardado = ArgumentCaptor.forClass(Object.class);
        verify(creditos).insertar(guardado.capture());
        Credito c = (Credito) guardado.getValue();
        assertThat(r.estado()).isEqualTo(EstadoSolicitud.APROBADO);
        assertThat(r.numeroCredito()).isEqualTo(c.getNumeroCredito());
        assertThat(c.getEstado()).isEqualTo(EstadoCredito.APROBADO);
        assertThat(c.getTasaInteres()).isEqualByComparingTo("15");
        assertThat(c.getCuotas()).hasSize(12);
        assertThat(c.getCuotas().get(11).getSaldoCapital()).isEqualByComparingTo("0.00");
        verify(bitacora).registrar(eq("CREDITOS"), eq("APROBAR_SOLICITUD"), any(), any(), any(), any());
    }

    @Test
    void rechazarNoGeneraCreditoNiTabla() {
        when(usuario.tienePermiso("CREDITOS:APROBAR")).thenReturn(true);
        when(usuario.id()).thenReturn(3);
        when(creditos.solicitud("SOL-2026-000007", true)).thenReturn(Optional.of(pendiente()));

        SolicitudCreditoResponse r = servicio.resolver("SOL-2026-000007",
                new ResolucionSolicitudRequest(EstadoSolicitud.RECHAZADO, "Endeudamiento excesivo", null));

        assertThat(r.estado()).isEqualTo(EstadoSolicitud.RECHAZADO);
        assertThat(r.numeroCredito()).isNull();
        verify(creditos, never()).reservarIdCredito();
        verify(creditos, never()).insertar(any());
    }

    @Test
    void quienRegistraNoResuelveYNoSeApruebaMasDeLoSolicitado() {
        when(usuario.tienePermiso("CREDITOS:APROBAR")).thenReturn(true);
        when(creditos.solicitud("SOL-2026-000007", true)).thenReturn(Optional.of(pendiente()));
        assertThatThrownBy(() -> servicio.resolver("SOL-2026-000007",
                new ResolucionSolicitudRequest(EstadoSolicitud.APROBADO, "Cumple requisitos", null)))
                .hasMessageContaining("registró");

        when(usuario.id()).thenReturn(3);
        assertThatThrownBy(() -> servicio.resolver("SOL-2026-000007",
                new ResolucionSolicitudRequest(EstadoSolicitud.APROBADO, "Cumple requisitos", new BigDecimal("1200.01"))))
                .hasMessageContaining("no puede superar");
    }

    // ---------------------------------------------------------------- RF-016

    @Test
    void desembolsoEnEfectivoContabilizaYPasaAVigente() {
        Credito c = vigente(LocalDate.now());
        c.setEstado(EstadoCredito.APROBADO);
        c.setIdAsientoDesembolso(null);
        when(creditos.credito("CRE-2026-000009", true)).thenReturn(Optional.of(c));
        AsientoContable a = asiento(100);
        when(contable.automatico(any(), any(), any(), any(), any())).thenReturn(a);

        DesembolsoResponse r = servicio.desembolsar("CRE-2026-000009",
                new DesembolsoRequest(ModalidadEntrega.EFECTIVO, null, true));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<LineaContable>> lineas = ArgumentCaptor.forClass(List.class);
        verify(contable).automatico(eq(2), any(), any(), eq("CRE-2026-000009"), lineas.capture());
        assertThat(lineas.getValue()).containsExactly(
                new LineaContable(5, new BigDecimal("300.00"), BigDecimal.ZERO),
                new LineaContable(1, BigDecimal.ZERO, new BigDecimal("300.00")));
        assertThat(r.estado()).isEqualTo(EstadoCredito.VIGENTE);
        assertThat(r.numeroAsiento()).isEqualTo(100L);
        assertThat(c.getIdAsientoDesembolso()).isEqualTo(100L);
    }

    @Test
    void resumenDeDesembolsoNoGuardaYNoSeDesembolsaDosVeces() {
        Credito c = vigente(LocalDate.now());
        c.setEstado(EstadoCredito.APROBADO);
        c.setIdAsientoDesembolso(null);
        when(creditos.credito("CRE-2026-000009", true)).thenReturn(Optional.of(c));

        DesembolsoResponse r = servicio.desembolsar("CRE-2026-000009",
                new DesembolsoRequest(ModalidadEntrega.EFECTIVO, null, false));
        assertThat(r.numeroAsiento()).isNull();
        assertThat(c.getEstado()).isEqualTo(EstadoCredito.APROBADO);
        verifyNoInteractions(contable);

        c.setEstado(EstadoCredito.VIGENTE);
        assertThatThrownBy(() -> servicio.desembolsar("CRE-2026-000009",
                new DesembolsoRequest(ModalidadEntrega.EFECTIVO, null, true)))
                .hasMessageContaining("una vez");
    }

    // ---------------------------------------------------------------- RF-017

    @Test
    void pagoAtrasadoCobraMoraYContabilizaCapitalInteresYMora() {
        Credito c = vigente(LocalDate.now().minusDays(45).minusMonths(1));
        when(creditos.credito("CRE-2026-000009", true)).thenReturn(Optional.of(c));
        AsientoContable a = asiento(200);
        when(contable.automatico(any(), any(), any(), any(), any())).thenReturn(a);
        CuotaAmortizacion primera = c.getCuotas().get(0);

        PagoCuotasResponse r = servicio.pagar("CRE-2026-000009", new PagoCuotasRequest(1, true));

        int dias = CalculoMora.diasMora(primera.getFechaVencimiento(), LocalDate.now());
        assertThat(dias).isBetween(40, 50);
        assertThat(r.cuotas().get(0).diasMora()).isEqualTo(dias);
        BigDecimal mora = CalculoMora.valor(primera.getCapital(), new BigDecimal("3"), dias);
        assertThat(mora.signum()).isPositive();
        assertThat(r.totalMora()).isEqualByComparingTo(mora);
        assertThat(r.totalPagado()).isEqualByComparingTo(primera.getTotalCuota().add(mora));
        assertThat(r.numeroRecibo()).isEqualTo("REC-200");
        assertThat(primera.getEstado()).isEqualTo(EstadoCuota.PAGADA);
        assertThat(c.getSaldoCapital()).isEqualByComparingTo(new BigDecimal("300.00").subtract(primera.getCapital()));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<LineaContable>> lineas = ArgumentCaptor.forClass(List.class);
        verify(contable).automatico(any(), any(), any(), any(), lineas.capture());
        BigDecimal debe = lineas.getValue().stream().map(LineaContable::debe).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal haber = lineas.getValue().stream().map(LineaContable::haber).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(debe).isEqualByComparingTo(haber).isEqualByComparingTo(r.totalPagado());
    }

    @Test
    void pagarTodasLasCuotasCancelaElCredito() {
        Credito c = vigente(LocalDate.now());
        when(creditos.credito("CRE-2026-000009", true)).thenReturn(Optional.of(c));
        AsientoContable a = asiento(300);
        when(contable.automatico(any(), any(), any(), any(), any())).thenReturn(a);

        PagoCuotasResponse r = servicio.pagar("CRE-2026-000009", new PagoCuotasRequest(3, true));

        assertThat(r.totalCapital()).isEqualByComparingTo("300.00");
        assertThat(r.totalMora()).isEqualByComparingTo("0.00");
        assertThat(r.saldoCapital()).isEqualByComparingTo("0.00");
        assertThat(r.estado()).isEqualTo(EstadoCredito.CANCELADO);
    }

    @Test
    void noCobraMasCuotasDeLasPendientesYElResumenNoGuarda() {
        Credito c = vigente(LocalDate.now());
        when(creditos.credito("CRE-2026-000009", true)).thenReturn(Optional.of(c));

        assertThatThrownBy(() -> servicio.pagar("CRE-2026-000009", new PagoCuotasRequest(4, true)))
                .hasMessageContaining("3 cuotas");
        PagoCuotasResponse r = servicio.pagar("CRE-2026-000009", new PagoCuotasRequest(1, false));
        assertThat(r.numeroRecibo()).isNull();
        assertThat(c.getCuotas().get(0).getEstado()).isEqualTo(EstadoCuota.PENDIENTE);
        verifyNoInteractions(contable);
    }
}
