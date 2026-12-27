package com.grupo06.cajaahorro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.grupo06.cajaahorro.dto.CarteraCreditosResponse;
import com.grupo06.cajaahorro.dto.FormatoReporte;
import com.grupo06.cajaahorro.dto.HistorialAhorrosResponse;
import com.grupo06.cajaahorro.dto.ResumenAportacionesResponse;
import com.grupo06.cajaahorro.exception.AccesoFinancieroException;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.CodigoParametro;
import com.grupo06.cajaahorro.model.EstadoCredito;
import com.grupo06.cajaahorro.model.TipoCuenta;
import com.grupo06.cajaahorro.repository.ReporteRepository;
import com.grupo06.cajaahorro.repository.ReporteRepository.CuentaReporte;
import com.grupo06.cajaahorro.repository.ReporteRepository.FilaAportacion;
import com.grupo06.cajaahorro.repository.ReporteRepository.FilaCartera;
import com.grupo06.cajaahorro.repository.ReporteRepository.FilaMovimiento;

/**
 * RF-021 y RF-022 con el repositorio de reportes simulado: saldo inicial + movimientos = saldo al
 * corte, recorte de la fecha "hasta" cuando es futura y permisos de exportación (REPORTES:EXPORTAR).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ServicioReportesTest {

    @Mock ReporteRepository reportes;
    @Mock ParametroService parametros;
    @Mock UsuarioActual usuario;

    ServicioReportes servicio;

    @BeforeEach
    void preparar() {
        servicio = new ServicioReportes(reportes, parametros, usuario);
    }

    // ---------------------------------------------------------------- exigirFormato

    @Test
    void formatoJsonNoExigePermiso() {
        servicio.exigirFormato(FormatoReporte.JSON);
        verifyNoInteractions(usuario);
    }

    @Test
    void formatoPdfOXlsxExigenPermisoReportesExportar() {
        when(usuario.tienePermiso("REPORTES:EXPORTAR")).thenReturn(false);
        assertThatThrownBy(() -> servicio.exigirFormato(FormatoReporte.PDF))
                .isInstanceOf(AccesoFinancieroException.class).hasMessageContaining("exportar");
        assertThatThrownBy(() -> servicio.exigirFormato(FormatoReporte.XLSX))
                .isInstanceOf(AccesoFinancieroException.class);

        when(usuario.tienePermiso("REPORTES:EXPORTAR")).thenReturn(true);
        assertThatCode(() -> servicio.exigirFormato(FormatoReporte.XLSX)).doesNotThrowAnyException();
    }

    // ---------------------------------------------------------------- RF-021 (a) Historial de Ahorros

    @Test
    void calculaElSaldoAlCorteConIngresosYEgresos() {
        LocalDate desde = LocalDate.now().minusDays(10);
        LocalDate hasta = LocalDate.now();
        var cuenta = new CuentaReporte(1, "CTA-1", "0102030405", "Ana Pérez", new BigDecimal("500.00"));
        when(reportes.cuentas(TipoCuenta.AHORRO_VISTA, "CTA-1", null)).thenReturn(List.of(cuenta));
        when(reportes.saldoAntesDe(eq(1), any())).thenReturn(Optional.of(new BigDecimal("300.00")));
        when(reportes.movimientos(eq(1), any(), any())).thenReturn(List.of(
                new FilaMovimiento("50", LocalDateTime.now(), "DEPOSITO", new BigDecimal("250.00"),
                        new BigDecimal("550.00"), "Depósito"),
                new FilaMovimiento("51", LocalDateTime.now(), "RETIRO", new BigDecimal("50.00"),
                        new BigDecimal("500.00"), "Retiro")));

        HistorialAhorrosResponse r = servicio.historialAhorros("CTA-1", null, desde, hasta);

        assertThat(r.cuentas()).hasSize(1);
        var h = r.cuentas().get(0);
        assertThat(h.saldoInicial()).isEqualByComparingTo("300.00");
        assertThat(h.totalIngresos()).isEqualByComparingTo("250.00");
        assertThat(h.totalEgresos()).isEqualByComparingTo("50.00");
        assertThat(h.saldoCorte()).isEqualByComparingTo("500.00");
        assertThat(h.saldoActual()).isEqualByComparingTo("500.00");
        assertThat(h.cuadraConSaldoActual()).isTrue();
        assertThat(h.movimientos()).hasSize(2);
        verify(reportes).movimientos(1, desde.atStartOfDay(), hasta.plusDays(1).atStartOfDay());
        verify(reportes).saldoAntesDe(1, desde.atStartOfDay());
    }

    @Test
    void sinMovimientosPreviosElSaldoInicialEsCero() {
        var cuenta = new CuentaReporte(1, "CTA-1", "0102030405", "Ana Pérez", BigDecimal.ZERO.setScale(2));
        when(reportes.cuentas(any(), any(), any())).thenReturn(List.of(cuenta));
        when(reportes.saldoAntesDe(eq(1), any())).thenReturn(Optional.empty());
        when(reportes.movimientos(eq(1), any(), any())).thenReturn(List.of());

        HistorialAhorrosResponse r = servicio.historialAhorros("CTA-1", null, LocalDate.now().minusDays(1),
                LocalDate.now());

        assertThat(r.cuentas().get(0).saldoInicial()).isEqualByComparingTo("0.00");
        assertThat(r.cuentas().get(0).saldoCorte()).isEqualByComparingTo("0.00");
    }

    @Test
    void rechazaSinNumeroDeCuentaNiCedula() {
        assertThatThrownBy(() -> servicio.historialAhorros(null, " ", LocalDate.now().minusDays(1), LocalDate.now()))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("número de cuenta o la cédula");
        verifyNoInteractions(reportes);
    }

    @Test
    void rechazaCuandoNoHayCuentasConEsosDatos() {
        when(reportes.cuentas(any(), any(), any())).thenReturn(List.of());
        assertThatThrownBy(() -> servicio.historialAhorros("CTA-X", null, LocalDate.now().minusDays(1),
                LocalDate.now())).isInstanceOf(RecursoNoEncontradoException.class).hasMessageContaining("ahorro");
    }

    @Test
    void rechazaUnRangoDeFechasInvalido() {
        LocalDate hoy = LocalDate.now();
        assertThatThrownBy(() -> servicio.historialAhorros("CTA-1", null, hoy, hoy.minusDays(1)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("posterior");
        assertThatThrownBy(() -> servicio.historialAhorros("CTA-1", null, hoy.plusDays(1), hoy.plusDays(2)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("futuro");
        verifyNoInteractions(reportes);
    }

    @Test
    void recortaLaFechaHastaAHoyCuandoEsFutura() {
        LocalDate hoy = LocalDate.now();
        var cuenta = new CuentaReporte(1, "CTA-1", "0102030405", "Ana Pérez", BigDecimal.ZERO.setScale(2));
        when(reportes.cuentas(any(), any(), any())).thenReturn(List.of(cuenta));
        when(reportes.saldoAntesDe(eq(1), any())).thenReturn(Optional.empty());
        when(reportes.movimientos(eq(1), any(), any())).thenReturn(List.of());

        HistorialAhorrosResponse r = servicio.historialAhorros("CTA-1", null, hoy.minusDays(5), hoy.plusDays(10));

        assertThat(r.fechaCorte()).isEqualTo(hoy);
        assertThat(r.hasta()).isEqualTo(hoy.plusDays(10));
    }

    @Test
    void generaLaTablaExportableDelHistorialConTotalesPorCuenta() {
        var linea = new HistorialAhorrosResponse.Linea(LocalDateTime.now(), "50", "DEPOSITO",
                new BigDecimal("250.00"), new BigDecimal("550.00"), "Depósito");
        var cuenta = new HistorialAhorrosResponse.CuentaHistorial("CTA-1", "0102030405", "Ana Pérez",
                new BigDecimal("300.00"), new BigDecimal("250.00"), BigDecimal.ZERO, new BigDecimal("550.00"),
                new BigDecimal("550.00"), true, List.of(linea));
        HistorialAhorrosResponse r = new HistorialAhorrosResponse(LocalDate.now().minusDays(1), LocalDate.now(),
                LocalDate.now(), List.of(cuenta));

        TablaExportable t = ServicioReportes.tabla(r);

        assertThat(t.titulo()).isEqualTo("Historial de Ahorros");
        assertThat(t.filas()).hasSize(3); // saldo inicial + 1 movimiento + saldo al corte
        assertThat(t.filas().get(0).toString()).isEqualTo("[CTA-1, Ana Pérez, , SALDO INICIAL, , 300.00]");
        assertThat(t.filas().get(2).toString())
                .isEqualTo("[CTA-1, Ingresos 250.00 · Egresos 0, , SALDO AL CORTE, , 550.00]");
    }

    // ---------------------------------------------------------------- RF-021 (b) Resumen de Aportaciones

    @Test
    void calculaElSaldoNetoPorTipoDeAportacion() {
        var cuenta = new CuentaReporte(2, "CTA-2", "0102030405", "Ana Pérez", new BigDecimal("120.00"));
        when(reportes.cuentas(TipoCuenta.APORTACION, null, "0102030405")).thenReturn(List.of(cuenta));
        when(reportes.aportaciones(eq(2), any(), any(), isNull())).thenReturn(List.of(
                new FilaAportacion(1, "Ordinaria", new BigDecimal("100.00"), new BigDecimal("20.00"), BigDecimal.ZERO)));

        ResumenAportacionesResponse r = servicio.resumenAportaciones(null, "0102030405", null,
                LocalDate.now().minusDays(5), LocalDate.now());

        var c = r.cuentas().get(0);
        assertThat(c.tipos()).hasSize(1);
        assertThat(c.saldoInicial()).isEqualByComparingTo("100.00");
        assertThat(c.aportado()).isEqualByComparingTo("20.00");
        assertThat(c.retirado()).isEqualByComparingTo("0.00");
        assertThat(c.saldoNeto()).isEqualByComparingTo("120.00");
        assertThat(c.saldoActual()).isEqualByComparingTo("120.00");
        assertThat(c.cuadraConSaldoActual()).isTrue();
    }

    @Test
    void filtrarPorTipoDeAportacionNoCompararConSaldoActual() {
        var cuenta = new CuentaReporte(2, "CTA-2", "0102030405", "Ana Pérez", new BigDecimal("120.00"));
        when(reportes.cuentas(any(), any(), any())).thenReturn(List.of(cuenta));
        when(reportes.aportaciones(eq(2), any(), any(), eq(1))).thenReturn(List.of(
                new FilaAportacion(1, "Ordinaria", new BigDecimal("100.00"), new BigDecimal("20.00"), BigDecimal.ZERO)));

        ResumenAportacionesResponse r = servicio.resumenAportaciones("CTA-2", null, 1, LocalDate.now().minusDays(5),
                LocalDate.now());

        assertThat(r.cuentas().get(0).saldoActual()).isNull();
        assertThat(r.cuentas().get(0).cuadraConSaldoActual()).isNull();
        verify(reportes).aportaciones(eq(2), any(), any(), eq(1));
    }

    @Test
    void generaLaTablaExportableDeAportacionesConFilaDeTotal() {
        var tipo = new ResumenAportacionesResponse.PorTipo(1, "Ordinaria", new BigDecimal("100.00"),
                new BigDecimal("20.00"), BigDecimal.ZERO, new BigDecimal("120.00"));
        var cuenta = new ResumenAportacionesResponse.CuentaAportaciones("CTA-2", "0102030405", "Ana Pérez",
                List.of(tipo), new BigDecimal("100.00"), new BigDecimal("20.00"), BigDecimal.ZERO,
                new BigDecimal("120.00"), new BigDecimal("120.00"), true);
        ResumenAportacionesResponse r = new ResumenAportacionesResponse(LocalDate.now().minusDays(5), LocalDate.now(),
                LocalDate.now(), List.of(cuenta));

        TablaExportable t = ServicioReportes.tabla(r);

        assertThat(t.titulo()).isEqualTo("Resumen de Aportaciones");
        assertThat(t.filas()).hasSize(2); // 1 tipo + 1 fila TOTAL
        assertThat(t.filas().get(1).toString()).isEqualTo("[CTA-2, Ana Pérez, TOTAL, 100.00, 20.00, 0, 120.00]");
    }

    // ---------------------------------------------------------------- RF-022 Cartera de Créditos

    private FilaCartera fila(String numero, BigDecimal monto, BigDecimal capitalPendiente, int diasMora,
                             BigDecimal mora, String estado) {
        return new FilaCartera(numero, "0102030405", "Ana Pérez", monto, new BigDecimal("15.0000"),
                LocalDate.now().minusMonths(1), 1, 2, capitalPendiente, new BigDecimal("10.00"),
                capitalPendiente.add(new BigDecimal("10.00")), diasMora > 0 ? 1 : 0,
                diasMora > 0 ? capitalPendiente : BigDecimal.ZERO, diasMora, mora, estado);
    }

    @Test
    void construyeLosTotalesDeLaCarteraSumandoTodasLasFilas() {
        LocalDate desde = LocalDate.now().minusMonths(2);
        LocalDate hasta = LocalDate.now();
        when(parametros.valorVigente(eq(CodigoParametro.TASA_MORA), any())).thenReturn(new BigDecimal("3.0000"));
        var f1 = fila("CRE-2026-000001", new BigDecimal("500.00"), new BigDecimal("200.00"), 0, BigDecimal.ZERO,
                "VIGENTE");
        var f2 = fila("CRE-2026-000002", new BigDecimal("300.00"), new BigDecimal("150.00"), 10, new BigDecimal("1.25"),
                "VENCIDO");
        when(reportes.cartera(eq(desde), eq(hasta), isNull(), isNull(), eq(new BigDecimal("3.0000"))))
                .thenReturn(List.of(f1, f2));

        CarteraCreditosResponse r = servicio.carteraCreditos(desde, hasta, null, null);

        assertThat(r.tasaMora()).isEqualByComparingTo("3.0000");
        assertThat(r.creditos()).hasSize(2);
        assertThat(r.totales().creditos()).isEqualTo(2);
        assertThat(r.totales().montoOtorgado()).isEqualByComparingTo("800.00");
        assertThat(r.totales().capitalPendiente()).isEqualByComparingTo("350.00");
        assertThat(r.totales().moraDevengada()).isEqualByComparingTo("1.25");
    }

    @Test
    void rechazaFiltrarLaCarteraPorEstadoAprobado() {
        assertThatThrownBy(() -> servicio.carteraCreditos(LocalDate.now().minusMonths(1), LocalDate.now(),
                EstadoCredito.APROBADO, null))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("VIGENTE, VENCIDO o CANCELADO");
        verifyNoInteractions(reportes);
    }

    @Test
    void siNoHayTasaDeMoraConfiguradaLaCarteraInformaCeroYTasaVacia() {
        LocalDate desde = LocalDate.now().minusMonths(1);
        LocalDate hasta = LocalDate.now();
        when(parametros.valorVigente(eq(CodigoParametro.TASA_MORA), any()))
                .thenThrow(new ReglaNegocioException("No hay una tasa de mora vigente", "tasaMora"));
        when(reportes.cartera(eq(desde), eq(hasta), isNull(), isNull(), eq(BigDecimal.ZERO))).thenReturn(List.of());

        CarteraCreditosResponse r = servicio.carteraCreditos(desde, hasta, null, null);

        assertThat(r.tasaMora()).isNull();
        assertThat(r.totales().creditos()).isZero();
        verify(reportes).cartera(eq(desde), eq(hasta), isNull(), isNull(), eq(BigDecimal.ZERO));
    }

    @Test
    void generaLaTablaExportableDeLaCarteraConFilaDeTotales() {
        var f1 = fila("CRE-2026-000001", new BigDecimal("500.00"), new BigDecimal("200.00"), 0, BigDecimal.ZERO,
                "VIGENTE");
        var totales = new CarteraCreditosResponse.Totales(1, new BigDecimal("500.00"), new BigDecimal("200.00"),
                new BigDecimal("10.00"), new BigDecimal("210.00"), BigDecimal.ZERO, BigDecimal.ZERO);
        CarteraCreditosResponse r = new CarteraCreditosResponse(LocalDate.now().minusMonths(1), LocalDate.now(),
                LocalDate.now(), null, new BigDecimal("3.0000"), List.of(f1), totales);

        TablaExportable t = ServicioReportes.tabla(r);

        assertThat(t.titulo()).isEqualTo("Cartera de Créditos");
        assertThat(t.filas()).hasSize(2); // 1 crédito + 1 fila TOTAL
        assertThat(t.filas().get(0).toString())
                .isEqualTo("[CRE-2026-000001, Ana Pérez, 500.00, 1/3, 200.00, 10.00, 210.00, 0, 0, VIGENTE]");
        assertThat(t.filas().get(1).toString())
                .isEqualTo("[TOTAL, 1 créditos, 500.00, , 200.00, 10.00, 210.00, , 0, Vencida 0]");
    }

    // ---------------------------------------------------------------- ramas restantes

    @Test
    void exigeLasDosFechas() {
        assertThatThrownBy(() -> servicio.historialAhorros("CTA-1", null, null, LocalDate.now()))
                .isInstanceOf(ReglaNegocioException.class).hasMessage("Indique las fechas desde y hasta");
        assertThatThrownBy(() -> servicio.carteraCreditos(LocalDate.now(), null, null, null))
                .isInstanceOf(ReglaNegocioException.class).hasMessage("Indique las fechas desde y hasta");
        verifyNoInteractions(reportes);
    }

    @Test
    void unPeriodoPasadoNoSeComparaConElSaldoActual() {
        LocalDate ayer = LocalDate.now().minusDays(1);
        var cuenta = new CuentaReporte(1, "CTA-1", "0102030405", "Ana Pérez", new BigDecimal("80.00"));
        when(reportes.cuentas(any(), any(), any())).thenReturn(List.of(cuenta));
        when(reportes.saldoAntesDe(eq(1), any())).thenReturn(Optional.empty());
        when(reportes.movimientos(eq(1), any(), any())).thenReturn(List.of());
        when(reportes.aportaciones(eq(1), any(), any(), isNull())).thenReturn(List.of());

        HistorialAhorrosResponse h = servicio.historialAhorros("CTA-1", null, ayer.minusDays(5), ayer);
        ResumenAportacionesResponse a = servicio.resumenAportaciones("CTA-1", null, null, ayer.minusDays(5), ayer);

        assertThat(h.cuentas().get(0).saldoActual()).isNull();
        assertThat(h.cuentas().get(0).cuadraConSaldoActual()).isNull();
        assertThat(a.cuentas().get(0).saldoActual()).isNull();
        assertThat(a.cuentas().get(0).cuadraConSaldoActual()).isNull();
        assertThat(ServicioReportes.tabla(h).subtitulo()).isEqualTo("Del " + ayer.minusDays(5) + " al " + ayer);
    }

    @Test
    void avisaCuandoElSaldoNoCuadraConLaCuenta() {
        var cuenta = new CuentaReporte(1, "CTA-1", "0102030405", "Ana Pérez", new BigDecimal("80.00"));
        when(reportes.cuentas(any(), any(), any())).thenReturn(List.of(cuenta));
        when(reportes.saldoAntesDe(eq(1), any())).thenReturn(Optional.empty());
        when(reportes.movimientos(eq(1), any(), any())).thenReturn(List.of());

        var h = servicio.historialAhorros("CTA-1", null, LocalDate.now(), LocalDate.now());

        assertThat(h.cuentas().get(0).cuadraConSaldoActual()).isFalse();
    }

    @Test
    void indicaLaFechaDeCorteEnElSubtituloCuandoHastaEsFutura() {
        LocalDate hoy = LocalDate.now();
        var r = new HistorialAhorrosResponse(hoy, hoy.plusDays(3), hoy, List.of());

        assertThat(ServicioReportes.tabla(r).subtitulo())
                .isEqualTo("Del " + hoy + " al " + hoy.plusDays(3) + " · corte al " + hoy);
    }

    @Test
    void informaCuandoNoHayCuentasDeAportacion() {
        when(reportes.cuentas(any(), any(), any())).thenReturn(List.of());

        assertThatThrownBy(() -> servicio.resumenAportaciones(null, "0102030405", null, LocalDate.now(),
                LocalDate.now())).isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessage("No hay cuentas de aportación con esos datos");
    }

    @Test
    void pasaAlRepositorioElEstadoYLaCedulaDeLaCartera() {
        LocalDate hoy = LocalDate.now();
        when(parametros.valorVigente(eq(CodigoParametro.TASA_MORA), any())).thenReturn(new BigDecimal("3.0000"));

        CarteraCreditosResponse r = servicio.carteraCreditos(hoy.minusMonths(1), hoy.plusDays(1),
                EstadoCredito.VENCIDO, " 0102030405 ");

        assertThat(r.estado()).isEqualTo("VENCIDO");
        assertThat(r.fechaCorte()).isEqualTo(hoy);
        verify(reportes).cartera(hoy.minusMonths(1), hoy, "0102030405", "VENCIDO", new BigDecimal("3.0000"));
    }
}
