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
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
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

    private Cuenta cuentaDe(Socio titular, String numero, EstadoCuenta estado) {
        Cuenta c = new Cuenta();
        c.setSocio(titular);
        c.setNumeroCuenta(numero);
        c.setTipoCuenta(TipoCuenta.AHORRO_VISTA);
        c.setFechaApertura(LocalDate.now());
        c.setSaldo(BigDecimal.ZERO.setScale(2));
        c.setSaldoPignorado(BigDecimal.ZERO.setScale(2));
        c.setEstado(estado);
        return c;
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

    @Test
    void rechazaSiElSocioTieneUnCreditoConCuotasVencidas() {
        when(creditos.tieneCreditoEnMora(eq(1), any())).thenReturn(true);
        assertThatThrownBy(() -> servicio.registrarSolicitud(solicitud("1000.00", 12)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("cuotas vencidas");
        verify(creditos, never()).insertar(any());
    }

    @Test
    void rechazaUnGaranteNoRegistradoInactivoOQueEsElMismoSocio() {
        when(socios.findByCedula("0203040506")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> servicio.registrarSolicitud(
                new SolicitudCreditoRequest(CEDULA, new BigDecimal("1000.00"), 12, FrecuenciaPago.MENSUAL,
                        "Capital de trabajo", "0203040506", null)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("no está registrado");

        Socio garanteInactivo = new Socio();
        garanteInactivo.setIdSocio(5);
        garanteInactivo.setCedula("0203040506");
        garanteInactivo.setEstado(EstadoSocio.INACTIVO);
        when(socios.findByCedula("0203040506")).thenReturn(Optional.of(garanteInactivo));
        assertThatThrownBy(() -> servicio.registrarSolicitud(
                new SolicitudCreditoRequest(CEDULA, new BigDecimal("1000.00"), 12, FrecuenciaPago.MENSUAL,
                        "Capital de trabajo", "0203040506", null)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("otro socio activo");

        assertThatThrownBy(() -> servicio.registrarSolicitud(
                new SolicitudCreditoRequest(CEDULA, new BigDecimal("1000.00"), 12, FrecuenciaPago.MENSUAL,
                        "Capital de trabajo", CEDULA, null)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("otro socio activo");
        verify(creditos, never()).insertar(any());
    }

    @Test
    void rechazaUnaCuentaDeGarantiaInexistenteInactivaOAjena() {
        when(cuentas.findByNumeroCuenta("CTA-X")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> servicio.registrarSolicitud(
                new SolicitudCreditoRequest(CEDULA, new BigDecimal("1000.00"), 12, FrecuenciaPago.MENSUAL,
                        "Capital de trabajo", null, "CTA-X")))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("no existe");

        Socio otro = new Socio();
        otro.setIdSocio(99);
        otro.setCedula("0999999999");
        when(cuentas.findByNumeroCuenta("CTA-AJENA")).thenReturn(Optional.of(cuentaDe(otro, "CTA-AJENA", EstadoCuenta.ACTIVA)));
        assertThatThrownBy(() -> servicio.registrarSolicitud(
                new SolicitudCreditoRequest(CEDULA, new BigDecimal("1000.00"), 12, FrecuenciaPago.MENSUAL,
                        "Capital de trabajo", null, "CTA-AJENA")))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("activa y ser del socio");

        when(cuentas.findByNumeroCuenta("CTA-BLOQ")).thenReturn(Optional.of(cuentaDe(socio, "CTA-BLOQ", EstadoCuenta.BLOQUEADA)));
        assertThatThrownBy(() -> servicio.registrarSolicitud(
                new SolicitudCreditoRequest(CEDULA, new BigDecimal("1000.00"), 12, FrecuenciaPago.MENSUAL,
                        "Capital de trabajo", null, "CTA-BLOQ")))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("activa y ser del socio");
        verify(creditos, never()).insertar(any());
    }

    @Test
    void aceptaUnGaranteYUnaCuentaDeGarantiaValidos() {
        Socio garante = new Socio();
        garante.setIdSocio(5);
        garante.setCedula("0203040506");
        garante.setEstado(EstadoSocio.ACTIVO);
        when(socios.findByCedula("0203040506")).thenReturn(Optional.of(garante));
        when(cuentas.findByNumeroCuenta("CTA-GAR")).thenReturn(Optional.of(cuentaDe(garante, "CTA-GAR", EstadoCuenta.ACTIVA)));

        SolicitudCreditoResponse r = servicio.registrarSolicitud(
                new SolicitudCreditoRequest(CEDULA, new BigDecimal("1000.00"), 12, FrecuenciaPago.MENSUAL,
                        "Capital de trabajo", "0203040506", "CTA-GAR"));

        assertThat(r.cedulaGarante()).isEqualTo("0203040506");
        assertThat(r.numeroCuentaGarantia()).isEqualTo("CTA-GAR");
        verify(creditos).insertar(any(SolicitudCredito.class));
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

    // ---------------------------------------------------------------- consultas

    @Test
    void listarSolicitudesDelegaElFiltroAlRepositorio() {
        when(creditos.solicitudes(EstadoSolicitud.PENDIENTE_EVALUACION)).thenReturn(List.of(pendiente()));

        List<SolicitudCreditoResponse> r = servicio.listarSolicitudes(EstadoSolicitud.PENDIENTE_EVALUACION);

        assertThat(r).hasSize(1);
        assertThat(r.get(0).numeroSolicitud()).isEqualTo("SOL-2026-000007");
        verify(creditos).solicitudes(EstadoSolicitud.PENDIENTE_EVALUACION);
    }

    @Test
    void evaluarCalculaTotalesDeAhorrosYAportacionesYMuestraElHistorial() {
        when(creditos.solicitud("SOL-2026-000007", false)).thenReturn(Optional.of(pendiente()));
        Cuenta ahorro = cuentaDe(socio, "CTA-1", EstadoCuenta.ACTIVA);
        ahorro.setTipoCuenta(TipoCuenta.AHORRO_VISTA);
        ahorro.setSaldo(new BigDecimal("400.00"));
        Cuenta aportacion = cuentaDe(socio, "CTA-2", EstadoCuenta.ACTIVA);
        aportacion.setTipoCuenta(TipoCuenta.APORTACION);
        aportacion.setSaldo(new BigDecimal("150.00"));
        when(cuentas.findBySocioIdSocioOrderByIdCuentaAsc(1)).thenReturn(List.of(ahorro, aportacion));
        when(creditos.creditosDelSocio(1)).thenReturn(List.of(vigente(LocalDate.now().minusMonths(6))));

        EvaluacionSolicitudResponse r = servicio.evaluar("SOL-2026-000007");

        assertThat(r.totalAhorros()).isEqualByComparingTo("400.00");
        assertThat(r.totalAportaciones()).isEqualByComparingTo("150.00");
        assertThat(r.tasaVigente()).isEqualByComparingTo("15.0000");
        assertThat(r.cuentas()).hasSize(2);
        assertThat(r.historialCreditos()).hasSize(1);
        assertThat(r.historialCreditos().get(0).numeroCredito()).isEqualTo("CRE-2026-000009");
    }

    @Test
    void evaluarNoDevuelveTasaCuandoLaSolicitudYaFueResuelta() {
        SolicitudCredito resuelta = pendiente();
        resuelta.setEstado(EstadoSolicitud.APROBADO);
        when(creditos.solicitud("SOL-2026-000007", false)).thenReturn(Optional.of(resuelta));
        when(cuentas.findBySocioIdSocioOrderByIdCuentaAsc(1)).thenReturn(List.of());
        when(creditos.creditosDelSocio(1)).thenReturn(List.of());

        EvaluacionSolicitudResponse r = servicio.evaluar("SOL-2026-000007");

        assertThat(r.tasaVigente()).isNull();
        assertThat(r.totalAhorros()).isEqualByComparingTo("0.00");
    }

    @Test
    void listarConvierteLaCedulaEnBlancoANulo() {
        Credito c = vigente(LocalDate.now());
        when(creditos.creditos(null, EstadoCredito.VIGENTE)).thenReturn(List.of(c));

        List<CreditoResponse> r = servicio.listar("   ", EstadoCredito.VIGENTE);

        assertThat(r).hasSize(1);
        assertThat(r.get(0).numeroCredito()).isEqualTo("CRE-2026-000009");
        assertThat(r.get(0).cuotas()).isNull();
        verify(creditos).creditos(null, EstadoCredito.VIGENTE);
    }

    @Test
    void consultarDevuelveElCreditoConSusCuotas() {
        Credito c = vigente(LocalDate.now());
        when(creditos.credito("CRE-2026-000009", false)).thenReturn(Optional.of(c));

        CreditoResponse r = servicio.consultar("CRE-2026-000009");

        assertThat(r.estado()).isEqualTo(EstadoCredito.VIGENTE);
        assertThat(r.cuotas()).hasSize(3);
    }

    @Test
    void tablaExportableArmaFilasDeCuotasConEncabezadosYSubtitulo() {
        Credito c = vigente(LocalDate.now());
        when(creditos.credito("CRE-2026-000009", false)).thenReturn(Optional.of(c));

        TablaExportable t = servicio.tablaExportable("CRE-2026-000009");

        assertThat(t.titulo()).contains("CRE-2026-000009");
        assertThat(t.subtitulo()).contains("Ana Pérez", "300.00");
        assertThat(t.encabezados()).containsExactly("Cuota", "Vencimiento", "Capital", "Interés", "Total", "Saldo",
                "Estado");
        assertThat(t.filas()).hasSize(3);
        CuotaAmortizacion ultima = c.getCuotas().get(2);
        assertThat(t.filas().get(2).toString()).isEqualTo(List.of("3", ultima.getFechaVencimiento().toString(),
                ultima.getCapital(), ultima.getInteres(), ultima.getTotalCuota(), ultima.getSaldoCapital(),
                "PENDIENTE").toString());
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

    @Test
    void desembolsoPorAcreditacionRegistraElDepositoEnLaCuentaDelSocio() {
        Credito c = vigente(LocalDate.now());
        c.setEstado(EstadoCredito.APROBADO);
        c.setIdAsientoDesembolso(null);
        when(creditos.credito("CRE-2026-000009", true)).thenReturn(Optional.of(c));
        Cuenta destino = cuentaDe(socio, "CTA-AHORRO", EstadoCuenta.ACTIVA);
        destino.setTipoCuenta(TipoCuenta.AHORRO_VISTA);
        destino.setSaldo(new BigDecimal("100.00"));
        when(cuentas.findForUpdateByNumeroCuenta("CTA-AHORRO")).thenReturn(Optional.of(destino));
        when(movimientos.reservarNumero()).thenReturn(500L);
        AsientoContable a = asiento(150);
        when(contable.automatico(any(), any(), any(), any(), any())).thenReturn(a);

        DesembolsoResponse r = servicio.desembolsar("CRE-2026-000009",
                new DesembolsoRequest(ModalidadEntrega.ACREDITACION, "CTA-AHORRO", true));

        assertThat(destino.getSaldo()).isEqualByComparingTo("400.00");
        assertThat(r.numeroCuentaAhorro()).isEqualTo("CTA-AHORRO");
        assertThat(r.numeroComprobante()).isEqualTo("500");
        verify(movimientos).insertar(any(Movimiento.class));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<LineaContable>> lineas = ArgumentCaptor.forClass(List.class);
        verify(contable).automatico(any(), any(), any(), any(), lineas.capture());
        assertThat(lineas.getValue()).containsExactly(
                new LineaContable(5, new BigDecimal("300.00"), BigDecimal.ZERO),
                new LineaContable(7, BigDecimal.ZERO, new BigDecimal("300.00")));
    }

    @Test
    void rechazaAcreditacionSinCuentaOConCuentaDeOtroSocio() {
        Credito c = vigente(LocalDate.now());
        c.setEstado(EstadoCredito.APROBADO);
        c.setIdAsientoDesembolso(null);
        when(creditos.credito("CRE-2026-000009", true)).thenReturn(Optional.of(c));

        assertThatThrownBy(() -> servicio.desembolsar("CRE-2026-000009",
                new DesembolsoRequest(ModalidadEntrega.ACREDITACION, null, true)))
                .hasMessageContaining("cuenta de ahorro");

        Socio otro = new Socio();
        otro.setIdSocio(77);
        otro.setCedula("0777777777");
        Cuenta ajena = cuentaDe(otro, "CTA-AJENA", EstadoCuenta.ACTIVA);
        ajena.setTipoCuenta(TipoCuenta.AHORRO_VISTA);
        when(cuentas.findForUpdateByNumeroCuenta("CTA-AJENA")).thenReturn(Optional.of(ajena));
        assertThatThrownBy(() -> servicio.desembolsar("CRE-2026-000009",
                new DesembolsoRequest(ModalidadEntrega.ACREDITACION, "CTA-AJENA", true)))
                .hasMessageContaining("mismo socio");
        verifyNoInteractions(contable);
    }

    @Test
    void rechazaEfectivoConUnaCuentaDeAhorroIndicada() {
        Credito c = vigente(LocalDate.now());
        c.setEstado(EstadoCredito.APROBADO);
        c.setIdAsientoDesembolso(null);
        when(creditos.credito("CRE-2026-000009", true)).thenReturn(Optional.of(c));

        assertThatThrownBy(() -> servicio.desembolsar("CRE-2026-000009",
                new DesembolsoRequest(ModalidadEntrega.EFECTIVO, "CTA-1", true)))
                .hasMessageContaining("no lleva cuenta de ahorro");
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
        verify(contable).automatico(any(), any(), eq("PAGO crédito CRE-2026-000009 · cuota(s) 1-3"), any(), any());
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

    // ---------------------------------------------------------------- ramas y casos de error restantes

    private Credito porDesembolsar() {
        Credito c = vigente(LocalDate.now());
        c.setEstado(EstadoCredito.APROBADO);
        c.setIdAsientoDesembolso(null);
        when(creditos.credito(eq("CRE-2026-000009"), anyBoolean())).thenReturn(Optional.of(c));
        return c;
    }

    @Test
    void informaCuandoElSocioLaSolicitudElCreditoOLaCuentaNoExisten() {
        when(socios.findByCedula(CEDULA)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> servicio.registrarSolicitud(solicitud("1000.00", 12)))
                .isInstanceOf(RecursoNoEncontradoException.class).hasMessageContaining(CEDULA);
        assertThatThrownBy(() -> servicio.evaluar("SOL-X"))
                .isInstanceOf(RecursoNoEncontradoException.class).hasMessageContaining("SOL-X");
        assertThatThrownBy(() -> servicio.consultar("CRE-X"))
                .isInstanceOf(RecursoNoEncontradoException.class).hasMessageContaining("CRE-X");

        porDesembolsar();
        assertThatThrownBy(() -> servicio.desembolsar("CRE-2026-000009",
                new DesembolsoRequest(ModalidadEntrega.ACREDITACION, "NO-HAY", true)))
                .isInstanceOf(RecursoNoEncontradoException.class).hasMessage("Cuenta no disponible");
        verifyNoInteractions(contable);
    }

    @Test
    void ignoraGaranteYGarantiaEnBlanco() {
        SolicitudCreditoResponse r = servicio.registrarSolicitud(new SolicitudCreditoRequest(CEDULA,
                new BigDecimal("1000.00"), 12, FrecuenciaPago.MENSUAL, "Capital de trabajo", " ", " "));

        assertThat(r.cedulaGarante()).isNull();
        assertThat(r.numeroCuentaGarantia()).isNull();
    }

    @Test
    void aceptaComoGarantiaUnaCuentaPropiaSinGarante() {
        when(cuentas.findByNumeroCuenta("CTA-PROPIA"))
                .thenReturn(Optional.of(cuentaDe(socio, "CTA-PROPIA", EstadoCuenta.ACTIVA)));

        SolicitudCreditoResponse r = servicio.registrarSolicitud(new SolicitudCreditoRequest(CEDULA,
                new BigDecimal("1000.00"), 12, FrecuenciaPago.MENSUAL, "Capital de trabajo", null, "CTA-PROPIA"));

        assertThat(r.numeroCuentaGarantia()).isEqualTo("CTA-PROPIA");
    }

    @Test
    void elComitePuedeAprobarUnMontoMenorAlSolicitado() {
        when(usuario.tienePermiso("CREDITOS:APROBAR")).thenReturn(true);
        when(usuario.id()).thenReturn(3);
        when(creditos.solicitud("SOL-2026-000007", true)).thenReturn(Optional.of(pendiente()));

        servicio.resolver("SOL-2026-000007", new ResolucionSolicitudRequest(EstadoSolicitud.APROBADO,
                "Capacidad de pago limitada", new BigDecimal("800")));

        ArgumentCaptor<Object> guardado = ArgumentCaptor.forClass(Object.class);
        verify(creditos).insertar(guardado.capture());
        Credito c = (Credito) guardado.getValue();
        assertThat(c.getMontoAprobado()).isEqualTo(new BigDecimal("800.00"));
        assertThat(c.getCuotas().stream().map(CuotaAmortizacion::getCapital).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("800.00");
    }

    @Test
    void noDesembolsaUnCreditoQueYaTieneAsiento() {
        Credito c = porDesembolsar();
        c.setIdAsientoDesembolso(50L);

        assertThatThrownBy(() -> servicio.desembolsar("CRE-2026-000009",
                new DesembolsoRequest(ModalidadEntrega.EFECTIVO, null, true))).hasMessageContaining("una vez");
        verifyNoInteractions(contable);
    }

    @Test
    void resumenPorAcreditacionNoBloqueaLaCuentaNiMueveElSaldo() {
        porDesembolsar();
        Cuenta destino = cuentaDe(socio, "CTA-AHORRO", EstadoCuenta.ACTIVA);
        when(cuentas.findByNumeroCuenta("CTA-AHORRO")).thenReturn(Optional.of(destino));

        DesembolsoResponse r = servicio.desembolsar("CRE-2026-000009",
                new DesembolsoRequest(ModalidadEntrega.ACREDITACION, "CTA-AHORRO", false));

        assertThat(r.numeroCuentaAhorro()).isEqualTo("CTA-AHORRO");
        assertThat(r.numeroAsiento()).isNull();
        assertThat(destino.getSaldo()).isEqualByComparingTo("0.00");
        verify(cuentas, never()).findForUpdateByNumeroCuenta(any());
        verifyNoInteractions(contable, movimientos);
    }

    @Test
    void efectivoAdmiteElNumeroDeCuentaEnBlanco() {
        porDesembolsar();

        DesembolsoResponse r = servicio.desembolsar("CRE-2026-000009",
                new DesembolsoRequest(ModalidadEntrega.EFECTIVO, "  ", false));

        assertThat(r.numeroCuentaAhorro()).isNull();
        assertThat(r.monto()).isEqualByComparingTo("300.00");
    }

    @Test
    void soloAcreditaEnUnaCuentaDeAhorroActiva() {
        porDesembolsar();
        Cuenta aportacion = cuentaDe(socio, "CTA-APO", EstadoCuenta.ACTIVA);
        aportacion.setTipoCuenta(TipoCuenta.APORTACION);
        when(cuentas.findForUpdateByNumeroCuenta("CTA-APO")).thenReturn(Optional.of(aportacion));
        when(cuentas.findForUpdateByNumeroCuenta("CTA-BLOQ"))
                .thenReturn(Optional.of(cuentaDe(socio, "CTA-BLOQ", EstadoCuenta.BLOQUEADA)));

        for (String numero : List.of("CTA-APO", "CTA-BLOQ")) {
            assertThatThrownBy(() -> servicio.desembolsar("CRE-2026-000009",
                    new DesembolsoRequest(ModalidadEntrega.ACREDITACION, numero, true)))
                    .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("ahorro a la vista activa");
        }
        assertThatThrownBy(() -> servicio.desembolsar("CRE-2026-000009",
                new DesembolsoRequest(ModalidadEntrega.ACREDITACION, " ", true)))
                .hasMessageContaining("Indique la cuenta");
        verifyNoInteractions(contable);
    }

    @Test
    void alDesembolsarBloqueaLaCuentaDeGarantia() {
        Credito c = porDesembolsar();
        Cuenta garantia = cuentaDe(socio, "CTA-GAR", EstadoCuenta.ACTIVA);
        garantia.setIdCuenta(33);
        c.getSolicitud().setCuentaGarantia(garantia);
        AsientoContable a = asiento(101);
        when(contable.automatico(any(), any(), any(), any(), any())).thenReturn(a);

        servicio.desembolsar("CRE-2026-000009", new DesembolsoRequest(ModalidadEntrega.EFECTIVO, null, true));

        verify(cuentas).findForUpdateByIdCuenta(33);
    }

    @Test
    void noBloqueaDosVecesCuandoLaGarantiaEsLaCuentaDeDestino() {
        Credito c = porDesembolsar();
        Cuenta destino = cuentaDe(socio, "CTA-AHORRO", EstadoCuenta.ACTIVA);
        destino.setIdCuenta(33);
        c.getSolicitud().setCuentaGarantia(destino);
        when(cuentas.findForUpdateByNumeroCuenta("CTA-AHORRO")).thenReturn(Optional.of(destino));
        when(movimientos.reservarNumero()).thenReturn(501L);
        AsientoContable a = asiento(102);
        when(contable.automatico(any(), any(), any(), any(), any())).thenReturn(a);

        servicio.desembolsar("CRE-2026-000009",
                new DesembolsoRequest(ModalidadEntrega.ACREDITACION, "CTA-AHORRO", true));

        verify(cuentas, never()).findForUpdateByIdCuenta(any());
    }

    @Test
    void noCobraUnCreditoSinDesembolsarNiCancelado() {
        Credito c = porDesembolsar();
        for (EstadoCredito estado : List.of(EstadoCredito.APROBADO, EstadoCredito.CANCELADO)) {
            c.setEstado(estado);
            assertThatThrownBy(() -> servicio.pagar("CRE-2026-000009", new PagoCuotasRequest(1, true)))
                    .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("VIGENTE o VENCIDO");
        }
        verifyNoInteractions(contable);
    }

    @Test
    void cobraUnCreditoVencidoYLoDevuelveAVigenteAlPonerseAlDia() {
        Credito c = vigente(LocalDate.now().minusDays(45).minusMonths(1));
        c.evaluarMora(LocalDate.now());
        assertThat(c.getEstado()).isEqualTo(EstadoCredito.VENCIDO);
        when(creditos.credito("CRE-2026-000009", true)).thenReturn(Optional.of(c));
        AsientoContable a = asiento(201);
        when(contable.automatico(any(), any(), any(), any(), any())).thenReturn(a);
        int atrasadas = (int) c.getCuotas().stream().filter(q -> q.getEstado() == EstadoCuota.VENCIDA).count();

        PagoCuotasResponse r = servicio.pagar("CRE-2026-000009", new PagoCuotasRequest(atrasadas, true));

        assertThat(r.estado()).isEqualTo(EstadoCredito.VIGENTE);
        assertThat(r.totalMora()).isPositive();
    }

    @Test
    void sinInteresElAsientoNoLlevaLineaDeIntereses() {
        Credito c = vigente(LocalDate.now());
        CuotaAmortizacion primera = c.getCuotas().get(0);
        primera.setInteres(new BigDecimal("0.00"));
        primera.setTotalCuota(primera.getCapital());
        when(creditos.credito("CRE-2026-000009", true)).thenReturn(Optional.of(c));
        AsientoContable a = asiento(202);
        when(contable.automatico(any(), any(), any(), any(), any())).thenReturn(a);

        servicio.pagar("CRE-2026-000009", new PagoCuotasRequest(1, true));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<LineaContable>> lineas = ArgumentCaptor.forClass(List.class);
        verify(contable).automatico(any(), any(), any(), any(), lineas.capture());
        assertThat(lineas.getValue()).containsExactly(
                new LineaContable(1, primera.getCapital(), BigDecimal.ZERO),
                new LineaContable(5, BigDecimal.ZERO, primera.getCapital()));
    }
}
