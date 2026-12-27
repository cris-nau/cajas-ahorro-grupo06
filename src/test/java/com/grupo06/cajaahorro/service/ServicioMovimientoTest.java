package com.grupo06.cajaahorro.service;

import static com.grupo06.cajaahorro.model.TipoCuenta.*;
import static com.grupo06.cajaahorro.model.TipoMovimiento.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import com.grupo06.cajaahorro.dto.LineaContable;
import com.grupo06.cajaahorro.dto.MovimientoRequest;
import com.grupo06.cajaahorro.dto.MovimientoResponse;
import com.grupo06.cajaahorro.exception.AccesoFinancieroException;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.AsientoContable;
import com.grupo06.cajaahorro.model.Cuenta;
import com.grupo06.cajaahorro.model.EstadoCuenta;
import com.grupo06.cajaahorro.model.EstadoSocio;
import com.grupo06.cajaahorro.model.Movimiento;
import com.grupo06.cajaahorro.model.Socio;
import com.grupo06.cajaahorro.model.TipoAsiento;
import com.grupo06.cajaahorro.model.TipoCuenta;
import com.grupo06.cajaahorro.model.TipoMovimiento;
import com.grupo06.cajaahorro.repository.CuentaRepository;
import com.grupo06.cajaahorro.repository.MovimientoRepository;
import com.grupo06.cajaahorro.repository.ReglasMovimientoRepository;
import com.grupo06.cajaahorro.repository.ReglasMovimientoRepository.ReglaAporte;
import com.grupo06.cajaahorro.service.ConfiguracionMovimiento.Cuentas;

/** Reglas de depósitos y retiros (RF-008 a RF-011) sin base de datos. MovimientoIT cubre la transacción real. */
class ServicioMovimientoTest {

    private static final int USUARIO = 5;
    private static final int ID_CUENTA = 10;
    private static final int TIPO_APORTE = 3;
    private static final int CAJA = 1;
    private static final int AHORROS = 2;
    private static final int APORTES = 7;
    private static final String NUMERO = "CTA-1";

    private final CuentaRepository cuentas = mock(CuentaRepository.class);
    private final MovimientoRepository movimientos = mock(MovimientoRepository.class);
    private final ReglasMovimientoRepository reglas = mock(ReglasMovimientoRepository.class);
    private final AccesoFinanciero acceso = mock(AccesoFinanciero.class);
    private final ConfiguracionMovimiento configuracion = mock(ConfiguracionMovimiento.class);
    private final LiquidacionAutorizada liquidacion = mock(LiquidacionAutorizada.class);
    private final ServicioContable contable = mock(ServicioContable.class);
    private final AuditoriaFinanciera auditoria = mock(AuditoriaFinanciera.class);
    private final ServicioMovimiento servicio = servicio(Optional.of(configuracion), Optional.of(liquidacion));

    private Socio socio;
    private Cuenta cuenta;

    private ServicioMovimiento servicio(Optional<ConfiguracionMovimiento> config,
                                        Optional<LiquidacionAutorizada> liquidaciones) {
        return new ServicioMovimiento(cuentas, movimientos, reglas, acceso, config, liquidaciones, contable, auditoria);
    }

    /** Punto de partida válido: cada prueba cambia solo la condición que quiere comprobar. */
    @BeforeEach
    void ventanillaLista() {
        socio = new Socio();
        socio.setIdSocio(1);
        socio.setNombres("Ana");
        socio.setApellidos("Loja");
        socio.setEstado(EstadoSocio.ACTIVO);
        cuenta = new Cuenta();
        cuenta.setIdCuenta(ID_CUENTA);
        cuenta.setSocio(socio);
        cuenta.setNumeroCuenta(NUMERO);
        cuenta.setTipoCuenta(AHORRO_VISTA);
        cuenta.setEstado(EstadoCuenta.ACTIVA);
        cuenta.setSaldo(new BigDecimal("500.00"));
        cuenta.setSaldoPignorado(new BigDecimal("0.00"));

        when(acceso.exigir(any())).thenReturn(USUARIO);
        when(cuentas.findForUpdateByNumeroCuenta(NUMERO)).thenReturn(Optional.of(cuenta));
        when(movimientos.bloquearSocio(1)).thenReturn(socio);
        when(movimientos.reservarNumero()).thenReturn(88L);
        when(movimientos.retiradoEnElDia(eq(ID_CUENTA), any())).thenReturn(new BigDecimal("0.00"));
        when(movimientos.saldoDelTipo(ID_CUENTA, TIPO_APORTE)).thenReturn(new BigDecimal("500.00"));
        when(configuracion.codigoLimiteDiario()).thenReturn("LIMITE");
        when(reglas.limite(eq("LIMITE"), any())).thenReturn(Optional.of(new BigDecimal("300.00")));
        when(reglas.tipo(TIPO_APORTE)).thenReturn(Optional.of(regla("10.00", false, true, true)));
        when(configuracion.cuentas(AHORRO_VISTA, DEPOSITO, null)).thenReturn(Optional.of(new Cuentas(CAJA, AHORROS)));
        when(configuracion.cuentas(AHORRO_VISTA, RETIRO, null)).thenReturn(Optional.of(new Cuentas(AHORROS, CAJA)));
        when(configuracion.cuentas(APORTACION, DEPOSITO, APORTES)).thenReturn(Optional.of(new Cuentas(CAJA, APORTES)));
        when(configuracion.cuentas(APORTACION, RETIRO, APORTES)).thenReturn(Optional.of(new Cuentas(APORTES, CAJA)));
        when(contable.automatico(any(), any(), any(), any(), any())).thenAnswer(i -> new AsientoContable(
                440L, i.getArgument(0), i.getArgument(1), i.getArgument(2), i.getArgument(3), TipoAsiento.AUTOMATICO));
    }

    private static ReglaAporte regla(String minimo, boolean fijo, boolean permiteRetiro, boolean activo) {
        return new ReglaAporte(APORTES, new BigDecimal(minimo), fijo, permiteRetiro, activo);
    }

    private static MovimientoRequest ahorro(String monto) {
        return new MovimientoRequest(NUMERO, new BigDecimal(monto), "Ventanilla", null, null, true);
    }

    private static MovimientoRequest aporte(String monto) {
        return new MovimientoRequest(NUMERO, new BigDecimal(monto), "Ventanilla", TIPO_APORTE, "2026-11", true);
    }

    private void rechaza(String mensaje, String campo, ThrowingCallable operacion) {
        assertThatThrownBy(operacion).isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining(mensaje).extracting("campo").isEqualTo(campo);
        comprobarSinRegistro("500.00");
    }

    private void comprobarSinRegistro(String saldo) {
        assertThat(cuenta.getSaldo()).isEqualTo(new BigDecimal(saldo));
        verify(movimientos, never()).reservarNumero();
        verify(movimientos, never()).insertar(any());
        verify(cuentas, never()).flush();
        verifyNoInteractions(contable, auditoria);
    }

    private List<LineaContable> lineasContabilizadas() {
        ArgumentCaptor<List<LineaContable>> lineas = ArgumentCaptor.captor();
        verify(contable).automatico(eq(USUARIO), any(), any(), eq("88"), lineas.capture());
        return lineas.getValue();
    }

    // --- Registro confirmado y resumen ---

    @Test
    void depositoConfirmadoActualizaSaldoAsientoMovimientoYAuditoria() {
        MovimientoResponse r = servicio.procesar(AHORRO_VISTA, DEPOSITO, ahorro("100.25"));

        assertThat(cuenta.getSaldo()).isEqualTo(new BigDecimal("600.25"));
        assertThat(lineasContabilizadas()).containsExactly(
                new LineaContable(CAJA, new BigDecimal("100.25"), BigDecimal.ZERO),
                new LineaContable(AHORROS, BigDecimal.ZERO, new BigDecimal("100.25")));

        var guardado = ArgumentCaptor.forClass(Movimiento.class);
        verify(movimientos).insertar(guardado.capture());
        Movimiento m = guardado.getValue();
        assertThat(m.getNumeroComprobante()).isEqualTo("88");
        assertThat(m.getTipoMovimiento()).isEqualTo(DEPOSITO);
        assertThat(m.getMonto()).isEqualTo(new BigDecimal("100.25"));
        assertThat(m.getSaldoPosterior()).isEqualTo(new BigDecimal("600.25"));
        assertThat(m.getIdUsuario()).isEqualTo(USUARIO);
        assertThat(m.getAsiento().getNumeroAsiento()).isEqualTo(440L);

        verify(auditoria).registrar(USUARIO, r.fechaHora(), "AHORROS", "DEPOSITO", "Movimiento", 88L, "500.00", "600.25");
        assertThat(r).isEqualTo(new MovimientoResponse("Ana Loja", NUMERO, AHORRO_VISTA, DEPOSITO,
                new BigDecimal("100.25"), new BigDecimal("600.25"), "Ventanilla", null, null,
                m.getFechaHora(), "88", 440L));
    }

    @Test
    void retiroConfirmadoRestaElSaldoEInvierteLasCuentas() {
        MovimientoResponse r = servicio.procesar(AHORRO_VISTA, RETIRO, ahorro("120"));

        assertThat(cuenta.getSaldo()).isEqualTo(new BigDecimal("380.00"));
        assertThat(r.monto()).isEqualTo(new BigDecimal("120.00"));
        assertThat(lineasContabilizadas()).containsExactly(
                new LineaContable(AHORROS, new BigDecimal("120.00"), BigDecimal.ZERO),
                new LineaContable(CAJA, BigDecimal.ZERO, new BigDecimal("120.00")));
        var guardado = ArgumentCaptor.forClass(Movimiento.class);
        verify(movimientos).insertar(guardado.capture());
        assertThat(guardado.getValue().getTipoMovimiento()).isEqualTo(RETIRO);
        assertThat(guardado.getValue().getMonto()).isEqualTo(new BigDecimal("120.00"));
        assertThat(guardado.getValue().getSaldoPosterior()).isEqualTo(new BigDecimal("380.00"));
        verify(auditoria).registrar(USUARIO, r.fechaHora(), "AHORROS", "RETIRO", "Movimiento", 88L, "500.00", "380.00");
    }

    @Test
    void registraElAsientoAntesDelMovimientoYLaAuditoriaAlFinal() {
        servicio.procesar(AHORRO_VISTA, DEPOSITO, ahorro("1.00"));

        var orden = inOrder(acceso, cuentas, contable, movimientos, auditoria);
        orden.verify(acceso).exigir(AccionFinanciera.DEPOSITAR_AHORRO);
        orden.verify(cuentas).findForUpdateByNumeroCuenta(NUMERO);
        orden.verify(contable).automatico(any(), any(), any(), any(), any());
        orden.verify(cuentas).flush();
        orden.verify(movimientos).insertar(any());
        orden.verify(auditoria).registrar(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(booleans = false)
    void sinConfirmacionSoloDevuelveElResumen(Boolean confirmar) {
        MovimientoResponse r = servicio.procesar(AHORRO_VISTA, DEPOSITO,
                new MovimientoRequest(NUMERO, new BigDecimal("100.00"), "Ventanilla", null, null, confirmar));

        assertThat(r.socio()).isEqualTo("Ana Loja");
        assertThat(r.saldoPosterior()).isEqualTo(new BigDecimal("600.00"));
        assertThat(r.fechaHora()).isNull();
        assertThat(r.numeroComprobante()).isNull();
        assertThat(r.numeroAsiento()).isNull();
        comprobarSinRegistro("500.00");
    }

    @Test
    void siFallaLaContabilidadNoCambiaElSaldoNiGuardaElMovimiento() {
        var fallo = new ReglaNegocioException("La jornada ya está cerrada", "fecha");
        doThrow(fallo).when(contable).automatico(any(), any(), any(), any(), any());

        assertThatThrownBy(() -> servicio.procesar(AHORRO_VISTA, DEPOSITO, ahorro("100.00"))).isSameAs(fallo);

        assertThat(cuenta.getSaldo()).isEqualTo(new BigDecimal("500.00"));
        verify(movimientos, never()).insertar(any());
        verifyNoInteractions(auditoria);
    }

    // --- Permisos y cuenta ---

    @ParameterizedTest
    @CsvSource({"AHORRO_VISTA,DEPOSITO,DEPOSITAR_AHORRO", "AHORRO_VISTA,RETIRO,RETIRAR_AHORRO",
            "APORTACION,DEPOSITO,DEPOSITAR_APORTACION", "APORTACION,RETIRO,RETIRAR_APORTACION"})
    void cadaOperacionExigeSuPropioPermisoAntesDeLeerLaCuenta(TipoCuenta tipo, TipoMovimiento operacion,
                                                              AccionFinanciera accion) {
        var denegado = new AccesoFinancieroException(HttpStatus.FORBIDDEN, "Acceso denegado");
        when(acceso.exigir(accion)).thenThrow(denegado);

        assertThatThrownBy(() -> servicio.procesar(tipo, operacion, ahorro("1.00"))).isSameAs(denegado);
        verifyNoInteractions(cuentas, movimientos, contable, auditoria);
    }

    @Test
    void informaCuandoLaCuentaNoExiste() {
        when(cuentas.findForUpdateByNumeroCuenta(NUMERO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.procesar(AHORRO_VISTA, DEPOSITO, ahorro("1.00")))
                .isInstanceOf(RecursoNoEncontradoException.class).hasMessage("Cuenta no disponible");
        comprobarSinRegistro("500.00");
    }

    @ParameterizedTest
    @CsvSource({"BLOQUEADA,AHORRO_VISTA", "CERRADA,AHORRO_VISTA", "ACTIVA,APORTACION"})
    void rechazaCuentasInactivasODeOtroTipo(EstadoCuenta estado, TipoCuenta tipo) {
        cuenta.setEstado(estado);
        cuenta.setTipoCuenta(tipo);
        rechaza("cuenta activa del tipo solicitado", "numeroCuenta",
                () -> servicio.procesar(AHORRO_VISTA, DEPOSITO, ahorro("1.00")));
    }

    // --- Ahorros ---

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void elRetiroExigeUnRespaldo(String concepto) {
        rechaza("respaldo o motivo", "concepto", () -> servicio.procesar(AHORRO_VISTA, RETIRO,
                new MovimientoRequest(NUMERO, new BigDecimal("1.00"), concepto, null, null, true)));
    }

    @Test
    void elDepositoNoExigeConceptoNiConsultaElLimiteDeRetiro() {
        servicio.procesar(AHORRO_VISTA, DEPOSITO,
                new MovimientoRequest(NUMERO, new BigDecimal("400.00"), null, null, null, true));

        assertThat(cuenta.getSaldo()).isEqualTo(new BigDecimal("900.00"));
        verifyNoInteractions(reglas);
    }

    @ParameterizedTest
    @CsvSource({"3,", ",2026-11"})
    void losAhorrosNoAdmitenDatosDeAportacion(Integer tipo, String periodo) {
        rechaza("no reciben tipo de aportación", "numeroCuenta", () -> servicio.procesar(AHORRO_VISTA, DEPOSITO,
                new MovimientoRequest(NUMERO, new BigDecimal("1.00"), "Ventanilla", tipo, periodo, true)));
    }

    @Test
    void noRetiraFondosPignorados() {
        cuenta.setSaldoPignorado(new BigDecimal("400.00"));
        rechaza("saldo disponible", "monto", () -> servicio.procesar(AHORRO_VISTA, RETIRO, ahorro("100.01")));
    }

    @Test
    void elLimiteDiarioSumaLoYaRetiradoYPermiteElValorExacto() {
        when(movimientos.retiradoEnElDia(ID_CUENTA, LocalDate.now())).thenReturn(new BigDecimal("200.00"));

        rechaza("límite diario acumulado", "monto",
                () -> servicio.procesar(AHORRO_VISTA, RETIRO, ahorro("100.01")));

        servicio.procesar(AHORRO_VISTA, RETIRO, ahorro("100.00"));
        assertThat(cuenta.getSaldo()).isEqualTo(new BigDecimal("400.00"));
        verify(reglas, times(2)).limite("LIMITE", LocalDate.now());
    }

    @Test
    void elResumenTambienRechazaUnRetiroSobreElLimite() {
        rechaza("límite diario acumulado", "monto", () -> servicio.procesar(AHORRO_VISTA, RETIRO,
                new MovimientoRequest(NUMERO, new BigDecimal("300.01"), "Ventanilla", null, null, false)));
    }

    @Test
    void unLimiteDeCeroEsValidoYBloqueaCualquierRetiro() {
        when(reglas.limite(eq("LIMITE"), any())).thenReturn(Optional.of(BigDecimal.ZERO));
        rechaza("límite diario acumulado", "monto", () -> servicio.procesar(AHORRO_VISTA, RETIRO, ahorro("0.01")));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "SIN_VIGENCIA", "NEGATIVO"})
    void noRetiraSinUnLimiteVigente(String codigo) {
        when(configuracion.codigoLimiteDiario()).thenReturn(codigo);
        when(reglas.limite(eq("NEGATIVO"), any())).thenReturn(Optional.of(new BigDecimal("-1")));
        rechaza("No hay un límite diario", null, () -> servicio.procesar(AHORRO_VISTA, RETIRO, ahorro("1.00")));
    }

    // --- Mapeo contable ---

    @ParameterizedTest
    @CsvSource({"1,", ",2", "2,2"})
    void rechazaUnMapeoContableIncompletoORepetido(Integer debe, Integer haber) {
        when(configuracion.cuentas(AHORRO_VISTA, DEPOSITO, null)).thenReturn(Optional.of(new Cuentas(debe, haber)));
        rechaza("mapeo contable", null, () -> servicio.procesar(AHORRO_VISTA, DEPOSITO, ahorro("1.00")));
    }

    @Test
    void rechazaLaOperacionSinConfiguracionOSinMapeo() {
        var sinConfiguracion = servicio(Optional.empty(), Optional.empty());
        rechaza("mapeo contable", null, () -> sinConfiguracion.procesar(AHORRO_VISTA, DEPOSITO, ahorro("1.00")));

        when(configuracion.cuentas(AHORRO_VISTA, DEPOSITO, null)).thenReturn(Optional.empty());
        rechaza("mapeo contable", null, () -> servicio.procesar(AHORRO_VISTA, DEPOSITO, ahorro("1.00")));
    }

    @Test
    void elMapeoDelAporteDebeIncluirLaCuentaDeSuTipo() {
        cuenta.setTipoCuenta(APORTACION);
        when(configuracion.cuentas(APORTACION, DEPOSITO, APORTES)).thenReturn(Optional.of(new Cuentas(CAJA, AHORROS)));
        rechaza("mapeo contable", null, () -> servicio.procesar(APORTACION, DEPOSITO, aporte("20.00")));
    }

    // --- Aportaciones ---

    @Test
    void depositaUnaAportacionConSuTipoYPeriodo() {
        cuenta.setTipoCuenta(APORTACION);

        MovimientoResponse r = servicio.procesar(APORTACION, DEPOSITO, aporte("10.00"));

        assertThat(cuenta.getSaldo()).isEqualTo(new BigDecimal("510.00"));
        assertThat(r.idTipoAportacion()).isEqualTo(TIPO_APORTE);
        assertThat(r.periodo()).isEqualTo("2026-11");
        assertThat(lineasContabilizadas()).extracting(LineaContable::idCuentaContable).containsExactly(CAJA, APORTES);
        var guardado = ArgumentCaptor.forClass(Movimiento.class);
        verify(movimientos).insertar(guardado.capture());
        assertThat(guardado.getValue().getIdTipoAportacion()).isEqualTo(TIPO_APORTE);
        assertThat(guardado.getValue().getPeriodo()).isEqualTo("2026-11");
        verify(auditoria).registrar(any(), any(), eq("APORTACIONES"), eq("DEPOSITO"), any(), any(), any(), any());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = 99)
    void exigeUnTipoDeAportacionExistente(Integer tipo) {
        cuenta.setTipoCuenta(APORTACION);
        rechaza("tipo de aportación válido", "idTipoAportacion", () -> servicio.procesar(APORTACION, DEPOSITO,
                new MovimientoRequest(NUMERO, new BigDecimal("20.00"), "Ventanilla", tipo, "2026-11", true)));
    }

    @ParameterizedTest
    @CsvSource({"INACTIVO,true", "ACTIVO,false"})
    void noRecibeAportesConElSocioOElTipoInactivo(EstadoSocio estado, boolean tipoActivo) {
        cuenta.setTipoCuenta(APORTACION);
        socio.setEstado(estado);
        when(reglas.tipo(TIPO_APORTE)).thenReturn(Optional.of(regla("10.00", false, true, tipoActivo)));
        rechaza("deben estar activos", null, () -> servicio.procesar(APORTACION, DEPOSITO, aporte("20.00")));
    }

    @Test
    void elDepositoDeAportacionExigeElPeriodo() {
        cuenta.setTipoCuenta(APORTACION);
        rechaza("período", "periodo", () -> servicio.procesar(APORTACION, DEPOSITO,
                new MovimientoRequest(NUMERO, new BigDecimal("20.00"), "Ventanilla", TIPO_APORTE, null, true)));
    }

    @ParameterizedTest
    @CsvSource({"false,9.99", "true,9.99", "true,10.01"})
    void respetaElMinimoYElValorFijoDelTipo(boolean fijo, String monto) {
        cuenta.setTipoCuenta(APORTACION);
        when(reglas.tipo(TIPO_APORTE)).thenReturn(Optional.of(regla("10.00", fijo, true, true)));
        rechaza("mínimo o valor fijo", "monto", () -> servicio.procesar(APORTACION, DEPOSITO, aporte(monto)));
    }

    @ParameterizedTest
    @CsvSource({"false,10.01", "true,10.00"})
    void aceptaMasDelMinimoOElValorFijoExacto(boolean fijo, String monto) {
        cuenta.setTipoCuenta(APORTACION);
        when(reglas.tipo(TIPO_APORTE)).thenReturn(Optional.of(regla("10.00", fijo, true, true)));

        servicio.procesar(APORTACION, DEPOSITO, aporte(monto));

        assertThat(cuenta.getSaldo()).isEqualTo(new BigDecimal("500.00").add(new BigDecimal(monto)));
    }

    @ParameterizedTest
    @CsvSource({"0.01,false", "0.00,true"})
    void noRetiraAportesQueGarantizanUnCredito(String pignorado, boolean garantiza) {
        cuenta.setTipoCuenta(APORTACION);
        cuenta.setSaldoPignorado(new BigDecimal(pignorado));
        when(reglas.garantizaCredito(ID_CUENTA)).thenReturn(garantiza);
        rechaza("garantizan un crédito", "numeroCuenta",
                () -> servicio.procesar(APORTACION, RETIRO, aporte("20.00")));
    }

    @Test
    void elSaldoDeOtroTipoNoFinanciaElRetiro() {
        cuenta.setTipoCuenta(APORTACION);
        when(movimientos.saldoDelTipo(ID_CUENTA, TIPO_APORTE)).thenReturn(new BigDecimal("50.00"));

        rechaza("Saldo insuficiente en el tipo", "monto",
                () -> servicio.procesar(APORTACION, RETIRO, aporte("50.01")));

        servicio.procesar(APORTACION, RETIRO, aporte("50.00"));
        assertThat(cuenta.getSaldo()).isEqualTo(new BigDecimal("450.00"));
        assertThat(lineasContabilizadas()).extracting(LineaContable::idCuentaContable).containsExactly(APORTES, CAJA);
    }

    @Test
    void unTipoRestringidoSoloSeRetiraConLiquidacionAutorizada() {
        cuenta.setTipoCuenta(APORTACION);
        when(reglas.tipo(TIPO_APORTE)).thenReturn(Optional.of(regla("10.00", false, false, true)));
        var sinLiquidaciones = servicio(Optional.of(configuracion), Optional.empty());

        rechaza("liquidación autorizada", "idTipoAportacion",
                () -> sinLiquidaciones.procesar(APORTACION, RETIRO, aporte("20.00")));
        rechaza("liquidación autorizada", "idTipoAportacion",
                () -> servicio.procesar(APORTACION, RETIRO, aporte("20.00")));

        when(liquidacion.verificar(USUARIO, ID_CUENTA, TIPO_APORTE, new BigDecimal("20.00"))).thenReturn(true);
        servicio.procesar(APORTACION, RETIRO, aporte("20.00"));
        assertThat(cuenta.getSaldo()).isEqualTo(new BigDecimal("480.00"));
    }

    // --- Comprobante ---

    private Movimiento movimientoGuardado(String concepto, String periodo) {
        cuenta.setSaldo(new BigDecimal("600.00"));
        var asiento = new AsientoContable(440L, USUARIO, LocalDateTime.of(2026, 12, 1, 9, 30), "Depósito", "88",
                TipoAsiento.AUTOMATICO);
        return new Movimiento(88L, cuenta, asiento, DEPOSITO, new BigDecimal("100.00"), null, concepto, periodo);
    }

    @Test
    void elComprobanteMuestraLosDatosDelMovimiento() {
        when(movimientos.buscarComprobante("88")).thenReturn(Optional.of(movimientoGuardado("Ventanilla", "2026-11")));

        TablaExportable tabla = servicio.comprobante("88");

        assertThat(tabla.subtitulo()).isEqualTo("N.º 88");
        assertThat(tabla.filas()).isEqualTo(List.of(
                List.of("Fecha y hora", "2026-12-01T09:30"), List.of("Cuenta", NUMERO), List.of("Operación", "DEPOSITO"),
                List.of("Monto USD", new BigDecimal("100.00")),
                List.of("Saldo posterior USD", new BigDecimal("600.00")),
                List.of("Concepto", "Ventanilla"), List.of("Período", "2026-11"), List.of("Asiento", "440")));
        verify(acceso).exigir(AccionFinanciera.EXPORTAR_COMPROBANTE);
    }

    @Test
    void elComprobanteDejaEnBlancoElConceptoYElPeriodoAusentes() {
        when(movimientos.buscarComprobante("88")).thenReturn(Optional.of(movimientoGuardado(null, null)));

        assertThat(servicio.comprobante("88").filas())
                .contains(List.of("Concepto", ""), List.of("Período", ""));
    }

    @Test
    void elComprobanteExigePermisoYDebeExistir() {
        assertThatThrownBy(() -> servicio.comprobante("99"))
                .isInstanceOf(RecursoNoEncontradoException.class).hasMessage("Comprobante no disponible");

        clearInvocations(movimientos);
        var denegado = new AccesoFinancieroException(HttpStatus.FORBIDDEN, "Acceso denegado");
        when(acceso.exigir(AccionFinanciera.EXPORTAR_COMPROBANTE)).thenThrow(denegado);
        assertThatThrownBy(() -> servicio.comprobante("88")).isSameAs(denegado);
        verifyNoInteractions(movimientos);
    }
}
