package com.grupo06.cajaahorro.service;

import static java.math.BigDecimal.ZERO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.grupo06.cajaahorro.dto.AsientoRequest;
import com.grupo06.cajaahorro.dto.LineaContable;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.AsientoContable;
import com.grupo06.cajaahorro.model.DetalleAsiento;
import com.grupo06.cajaahorro.model.TipoAsiento;
import com.grupo06.cajaahorro.repository.AsientoRepository;
import com.grupo06.cajaahorro.repository.AsientoRepository.Cuadre;

class ServicioContableTest {

    private static final LocalDateTime FECHA = LocalDateTime.of(2020, 7, 14, 8, 30);
    private static final LocalDate DIA = FECHA.toLocalDate();
    private static final BigDecimal MONTO = new BigDecimal("125.25");
    private static final LineaContable DEBE = new LineaContable(1, MONTO, ZERO);
    private static final LineaContable HABER = new LineaContable(2, ZERO, MONTO);
    private static final List<LineaContable> LINEAS = List.of(DEBE, HABER);

    private final AsientoRepository asientos = mock(AsientoRepository.class);
    private final AccesoFinanciero acceso = mock(AccesoFinanciero.class);
    private final AuditoriaFinanciera auditoria = mock(AuditoriaFinanciera.class);
    private final ServicioContable servicio = new ServicioContable(asientos, acceso, auditoria);

    @Test
    void automaticoAdmiteVariasContrapartidasConPrecisionExacta() {
        when(asientos.siguienteNumero()).thenReturn(440L);
        when(asientos.cuentasActivas(Set.of(1, 2, 3))).thenReturn(true);
        AsientoContable asiento = automatico(List.of(DEBE,
                new LineaContable(2, ZERO, new BigDecimal("125")),
                new LineaContable(3, ZERO, new BigDecimal("0.25"))));

        assertThat(asiento.getIdAsiento()).isEqualTo(440L);
        assertThat(asiento.getNumeroAsiento()).isEqualTo(440L);
        assertThat(asiento.getIdUsuario()).isEqualTo(5);
        assertThat(asiento.getTipoAsiento()).isEqualTo(TipoAsiento.AUTOMATICO);
        assertThat(asiento.getReferencia()).isEqualTo("OP-1");
        assertThat(asiento.getFechaHora()).isEqualTo(FECHA);
        assertThat(asiento.getLineas()).extracting(DetalleAsiento::getLinea)
                .containsExactly((short) 1, (short) 2, (short) 3);
        assertThat(asiento.totalDebe()).isEqualTo(MONTO);
        assertThat(asiento.totalHaber()).isEqualTo(MONTO);
        var orden = inOrder(asientos, auditoria);
        orden.verify(asientos).diaCerrado(DIA, false);
        orden.verify(asientos).cuentasActivas(Set.of(1, 2, 3));
        orden.verify(asientos).insertar(asiento);
        orden.verify(auditoria).registrar(eq(5), any(), eq("CONTABILIDAD"), eq("AUTOMATICO"),
                eq("AsientoContable"), eq(440L), isNull(), contains("125.25"));
    }

    @Test
    void conservaLimitesDeDecimal12_2SinRedondear() {
        when(asientos.cuentasActivas(Set.of(1, 2))).thenReturn(true);
        var maximo = new BigDecimal("9999999999.99");
        var asiento = automatico(List.of(new LineaContable(1, maximo, ZERO),
                new LineaContable(2, ZERO, maximo)));
        assertThat(asiento.totalDebe()).isEqualTo(maximo);
        assertThat(asiento.totalHaber()).isEqualTo(maximo);
    }

    @ParameterizedTest
    @CsvSource({"1,0,0", "1,1,1", "1,-1,0", "1,1,-1", "1,,0", "1,0,", "1,125.251,0",
            "1,10000000000,0", "0,125.25,0", ",125.25,0"})
    void validaCadaLineaTambienSiLlegaDesdeOtroServicio(Integer cuenta, BigDecimal debe, BigDecimal haber) {
        assertThatThrownBy(() -> automatico(List.of(new LineaContable(cuenta, debe, haber), HABER)))
                .isInstanceOf(ReglaNegocioException.class);
        comprobarSinRegistro();
    }

    @Test
    void rechazaLineasIncompletasOSinCuadre() {
        assertThatThrownBy(() -> automatico(null)).isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> automatico(List.of(DEBE))).isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> automatico(Arrays.asList(DEBE, null))).isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> automatico(List.of(HABER, HABER))).isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> automatico(List.of(DEBE, DEBE))).isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> automatico(List.of(DEBE, new LineaContable(2, ZERO, new BigDecimal("125.24")))))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("mismo importe");
        comprobarSinRegistro();
    }

    @Test
    void exigeOperadorFechaYCamposCompatiblesConElDdl() {
        assertThatThrownBy(() -> servicio.automatico(null, FECHA, "Pago", "A", LINEAS))
                .isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> servicio.automatico(0, FECHA, "Pago", "A", LINEAS))
                .isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> servicio.automatico(5, null, "Pago", "A", LINEAS))
                .isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> servicio.automatico(5, FECHA, " ".repeat(2), "A", LINEAS))
                .isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> servicio.automatico(5, FECHA, "A".repeat(201), "A", LINEAS))
                .isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> servicio.automatico(5, FECHA, "Pago", "A".repeat(51), LINEAS))
                .isInstanceOf(ReglaNegocioException.class);
        comprobarSinRegistro();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  "})
    void automaticoRequiereReferencia(String referencia) {
        assertThatThrownBy(() -> servicio.automatico(5, FECHA, "Pago", referencia, LINEAS))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("referencia");
        comprobarSinRegistro();
    }

    @Test
    void bloqueaCuentaInexistenteOInactiva() {
        when(asientos.cuentasActivas(Set.of(1, 2))).thenReturn(false);
        assertThatThrownBy(() -> automatico(LINEAS))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("activas");
        comprobarSinRegistro();
    }

    @Test
    void propagaFalloDePersistenciaAlCasoDeUso() {
        when(asientos.cuentasActivas(Set.of(1, 2))).thenReturn(true);
        doThrow(new IllegalStateException("Fallo simulado")).when(asientos).insertar(any());
        assertThatThrownBy(() -> automatico(LINEAS)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(auditoria);
    }

    @Test
    void ingresoAdministrativoAdmiteReferenciaOpcionalYUsaOperadorAutorizado() {
        when(acceso.exigir(AccionFinanciera.REGISTRAR_ASIENTO)).thenReturn(9);
        when(asientos.siguienteNumero()).thenReturn(1L);
        when(asientos.cuentasActivas(Set.of(1, 2))).thenReturn(true);
        var respuesta = servicio.administrativo(new AsientoRequest(DIA, "Ingreso", null, LINEAS));

        assertThat(respuesta.tipoAsiento()).isEqualTo(TipoAsiento.ADMINISTRATIVO);
        assertThat(respuesta.fechaHora().toLocalDate()).isEqualTo(DIA);
        assertThat(respuesta.idAsientoReversado()).isNull();
        assertThat(respuesta.referencia()).isNull();
        verify(auditoria).registrar(eq(9), any(), eq("CONTABILIDAD"), eq("ADMINISTRATIVO"),
                eq("AsientoContable"), eq(1L), isNull(), contains("125.25"));
    }

    @Test
    void reversoInvierteTodasLasLineasSinEditarOriginal() {
        AsientoContable original = original(TipoAsiento.ADMINISTRATIVO);
        when(asientos.siguienteNumero()).thenReturn(12L);
        when(asientos.cuentasActivas(Set.of(1, 2))).thenReturn(true);
        var reverso = servicio.reversar(11L);

        assertThat(reverso.tipoAsiento()).isEqualTo(TipoAsiento.REVERSO);
        assertThat(reverso.idAsiento()).isEqualTo(12L);
        assertThat(reverso.idAsientoReversado()).isEqualTo(11L);
        assertThat(reverso.lineas()).containsExactly(
                new LineaContable(1, ZERO.setScale(2), MONTO), new LineaContable(2, MONTO, ZERO.setScale(2)));
        assertThat(original.getLineas().getFirst().getDebe()).isEqualTo(MONTO);
        assertThat(original.getLineas().getLast().getHaber()).isEqualTo(MONTO);
        assertThat(original.getIdAsientoReversado()).isNull();
        verify(asientos, never()).insertar(original);
    }

    @Test
    void rechazaReversoInexistenteODuplicado() {
        assertThatThrownBy(() -> servicio.reversar(8L)).isInstanceOf(RecursoNoEncontradoException.class);
        original(TipoAsiento.ADMINISTRATIVO);
        when(asientos.tieneReverso(11L)).thenReturn(true);
        assertThatThrownBy(() -> servicio.reversar(11L))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("ya tiene un reverso");
        comprobarSinRegistro();
    }

    @Test
    void impideReversoContableAisladoDeUnMovimiento() {
        original(TipoAsiento.AUTOMATICO);
        assertThatThrownBy(() -> servicio.reversar(11L))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("administrativos");
        comprobarSinRegistro();
    }

    @Test
    void cierreRegistraElDiaContableYTotalesEnBitacora() {
        when(acceso.exigir(AccionFinanciera.CERRAR_DIA)).thenReturn(7);
        when(asientos.totales(DIA)).thenReturn(new Cuadre(MONTO, MONTO, true));
        var cierre = servicio.cerrarDia(DIA);
        assertThat(cierre.fecha()).isEqualTo(DIA);
        assertThat(cierre.debe()).isEqualTo(cierre.haber()).isEqualTo(MONTO);
        var orden = inOrder(asientos, auditoria);
        orden.verify(asientos).diaCerrado(DIA, true);
        orden.verify(asientos).totales(DIA);
        orden.verify(auditoria).registrar(eq(7), any(), eq("CONTABILIDAD"), eq("CIERRE_DIARIO"),
                eq("AsientoContable"), eq(DIA.toEpochDay()), isNull(), contains(DIA.toString()));
    }

    @Test
    void cierreDetectaTantoDescuadreTotalComoErroresQueSeCompensan() {
        when(asientos.totales(DIA)).thenReturn(new Cuadre(ZERO, MONTO, true), new Cuadre(MONTO, MONTO, false));
        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(() -> servicio.cerrarDia(DIA))
                    .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("descuadre");
        }
        comprobarSinRegistro();
    }

    @Test
    void noCierraFuturoNiAdmiteAsientosODobleCierreEnDiaCerrado() {
        when(asientos.diaCerrado(eq(DIA), anyBoolean())).thenReturn(true);
        assertThatThrownBy(() -> servicio.cerrarDia(LocalDate.now().plusDays(1)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("futura");
        assertThatThrownBy(() -> servicio.cerrarDia(DIA))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("cerrada");
        assertThatThrownBy(() -> automatico(LINEAS))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("cerrada");
        comprobarSinRegistro();
    }

    private AsientoContable automatico(List<LineaContable> lineas) {
        return servicio.automatico(5, FECHA, "Pago", "OP-1", lineas);
    }

    private AsientoContable original(TipoAsiento tipo) {
        var original = new AsientoContable(11L, 1, FECHA, "Original", "OP-11", tipo);
        original.agregarLinea(1, MONTO, ZERO);
        original.agregarLinea(2, ZERO, MONTO);
        when(acceso.exigir(AccionFinanciera.REVERSAR_ASIENTO)).thenReturn(7);
        when(asientos.buscarParaReverso(11L)).thenReturn(Optional.of(original));
        return original;
    }

    private void comprobarSinRegistro() {
        verify(asientos, never()).insertar(any());
        verifyNoInteractions(auditoria);
    }
}
