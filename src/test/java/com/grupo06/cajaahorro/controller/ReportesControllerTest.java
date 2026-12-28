package com.grupo06.cajaahorro.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.grupo06.cajaahorro.dto.CarteraCreditosResponse;
import com.grupo06.cajaahorro.dto.FormatoReporte;
import com.grupo06.cajaahorro.dto.HistorialAhorrosResponse;
import com.grupo06.cajaahorro.dto.ResumenAportacionesResponse;
import com.grupo06.cajaahorro.exception.AccesoFinancieroException;
import com.grupo06.cajaahorro.exception.ManejadorGlobalErrores;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.EstadoCredito;
import com.grupo06.cajaahorro.repository.ReporteRepository.FilaCartera;
import com.grupo06.cajaahorro.service.ServicioReportes;
import com.grupo06.cajaahorro.service.TablaExportable;

/**
 * RF-021 y RF-022 a través del controlador: formato JSON por defecto, descarga PDF/XLSX
 * (REPORTES:EXPORTAR vía ServicioReportes.exigirFormato) y el mapeo de errores a HTTP.
 */
class ReportesControllerTest {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final String HISTORIAL = "/api/reportes/historial-ahorros";
    private static final String APORTACIONES = "/api/reportes/resumen-aportaciones";
    private static final String CARTERA = "/api/reportes/cartera-creditos";

    private final ServicioReportes servicio = mock(ServicioReportes.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ReportesController(servicio))
            .setControllerAdvice(new ManejadorGlobalErrores()).build();

    // ---------------------------------------------------------------- RF-021 (a)

    private static HistorialAhorrosResponse historial() {
        var linea = new HistorialAhorrosResponse.Linea(java.time.LocalDateTime.now(), "50", "DEPOSITO",
                new BigDecimal("250.00"), new BigDecimal("550.00"), "Depósito");
        var cuenta = new HistorialAhorrosResponse.CuentaHistorial("CTA-1", "1710034065", "Ana Pérez",
                new BigDecimal("300.00"), new BigDecimal("250.00"), BigDecimal.ZERO, new BigDecimal("550.00"),
                new BigDecimal("550.00"), true, List.of(linea));
        return new HistorialAhorrosResponse(LocalDate.now().minusDays(10), LocalDate.now(), LocalDate.now(),
                List.of(cuenta));
    }

    @Test
    void historialDevuelveJsonPorDefectoSinExigirPermisoDeExportar() throws Exception {
        when(servicio.historialAhorros("CTA-1", null, LocalDate.now().minusDays(10), LocalDate.now()))
                .thenReturn(historial());

        mvc.perform(get(HISTORIAL).param("numeroCuenta", "CTA-1")
                        .param("desde", LocalDate.now().minusDays(10).toString())
                        .param("hasta", LocalDate.now().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cuentas[0].numeroCuenta").value("CTA-1"))
                .andExpect(jsonPath("$.cuentas[0].saldoCorte").value(550.00));
        verify(servicio).exigirFormato(FormatoReporte.JSON);
    }

    @Test
    void historialDescargaPdfCuandoSePideElFormato() throws Exception {
        when(servicio.historialAhorros(any(), any(), any(), any())).thenReturn(historial());

        byte[] pdf = mvc.perform(get(HISTORIAL).param("cedula", "1710034065")
                        .param("desde", LocalDate.now().minusDays(10).toString())
                        .param("hasta", LocalDate.now().toString()).param("formato", "PDF"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=historial-ahorros.pdf"))
                .andReturn().getResponse().getContentAsByteArray();

        try (var documento = Loader.loadPDF(pdf)) {
            assertThat(new PDFTextStripper().getText(documento)).contains("CTA-1", "550.00");
        }
        verify(servicio).exigirFormato(FormatoReporte.PDF);
    }

    @Test
    void rechazaExportarSinPermisoDeReportes() throws Exception {
        doThrow(new AccesoFinancieroException(HttpStatus.FORBIDDEN, "No tiene permiso para exportar reportes"))
                .when(servicio).exigirFormato(FormatoReporte.XLSX);

        mvc.perform(get(HISTORIAL).param("numeroCuenta", "CTA-1")
                        .param("desde", LocalDate.now().minusDays(10).toString())
                        .param("hasta", LocalDate.now().toString()).param("formato", "XLSX"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("No tiene permiso para exportar reportes"));
        verify(servicio, never()).historialAhorros(any(), any(), any(), any());
    }

    @Test
    void rechazaFaltaDeFechasObligatorias() throws Exception {
        mvc.perform(get(HISTORIAL).param("numeroCuenta", "CTA-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.desde").value("Indique el parámetro"));
        verifyNoInteractions(servicio);
    }

    @Test
    void traduceLosErroresDelServicioASuEstadoHttp() throws Exception {
        when(servicio.historialAhorros(any(), any(), any(), any()))
                .thenThrow(new ReglaNegocioException("Indique las fechas desde y hasta", "desde"))
                .thenThrow(new RecursoNoEncontradoException("No hay cuentas de ahorro con esos datos"));
        var solicitud = get(HISTORIAL).param("numeroCuenta", "CTA-1")
                .param("desde", LocalDate.now().minusDays(10).toString()).param("hasta", LocalDate.now().toString());

        mvc.perform(solicitud).andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.desde").value("Indique las fechas desde y hasta"));
        mvc.perform(solicitud).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("No hay cuentas de ahorro con esos datos"));
    }

    // ---------------------------------------------------------------- RF-021 (b)

    @Test
    void aportacionesFiltraPorTipoYDevuelveElSaldoNeto() throws Exception {
        var tipo = new ResumenAportacionesResponse.PorTipo(1, "Ordinaria", new BigDecimal("100.00"),
                new BigDecimal("20.00"), BigDecimal.ZERO, new BigDecimal("120.00"));
        var cuenta = new ResumenAportacionesResponse.CuentaAportaciones("CTA-2", "1710034065", "Ana Pérez",
                List.of(tipo), new BigDecimal("100.00"), new BigDecimal("20.00"), BigDecimal.ZERO,
                new BigDecimal("120.00"), null, null);
        var r = new ResumenAportacionesResponse(LocalDate.now().minusDays(5), LocalDate.now(), LocalDate.now(),
                List.of(cuenta));
        when(servicio.resumenAportaciones("CTA-2", null, 1, LocalDate.now().minusDays(5), LocalDate.now()))
                .thenReturn(r);

        mvc.perform(get(APORTACIONES).param("numeroCuenta", "CTA-2").param("idTipoAportacion", "1")
                        .param("desde", LocalDate.now().minusDays(5).toString())
                        .param("hasta", LocalDate.now().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cuentas[0].saldoNeto").value(120.00))
                .andExpect(jsonPath("$.cuentas[0].tipos[0].tipo").value("Ordinaria"));
        verify(servicio).resumenAportaciones("CTA-2", null, 1, LocalDate.now().minusDays(5), LocalDate.now());
    }

    @Test
    void aportacionesDescargaExcel() throws Exception {
        var cuenta = new ResumenAportacionesResponse.CuentaAportaciones("CTA-2", "1710034065", "Ana Pérez",
                List.of(), new BigDecimal("100.00"), new BigDecimal("20.00"), BigDecimal.ZERO,
                new BigDecimal("120.00"), new BigDecimal("120.00"), true);
        var r = new ResumenAportacionesResponse(LocalDate.now().minusDays(5), LocalDate.now(), LocalDate.now(),
                List.of(cuenta));
        when(servicio.resumenAportaciones(any(), any(), any(), any(), any())).thenReturn(r);

        byte[] xlsx = mvc.perform(get(APORTACIONES).param("cedula", "1710034065")
                        .param("desde", LocalDate.now().minusDays(5).toString())
                        .param("hasta", LocalDate.now().toString()).param("formato", "XLSX"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(XLSX))
                .andExpect(header().string("Content-Disposition", "attachment; filename=resumen-aportaciones.xlsx"))
                .andReturn().getResponse().getContentAsByteArray();

        try (var libro = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            assertThat(libro.getSheetAt(0).getRow(3).getCell(0).getStringCellValue()).isEqualTo("CTA-2");
        }
    }

    // ---------------------------------------------------------------- RF-022

    @Test
    void carteraFiltraPorEstadoYDevuelveLosTotales() throws Exception {
        var fila = new FilaCartera("CRE-2026-000009", "1710034065", "Ana Pérez", new BigDecimal("1000.00"),
                new BigDecimal("15.0000"), LocalDate.now().minusMonths(1), 1, 11, new BigDecimal("920.00"),
                new BigDecimal("50.00"), new BigDecimal("970.00"), 0, BigDecimal.ZERO, 0, BigDecimal.ZERO, "VIGENTE");
        var totales = new CarteraCreditosResponse.Totales(1, new BigDecimal("1000.00"), new BigDecimal("920.00"),
                new BigDecimal("50.00"), new BigDecimal("970.00"), BigDecimal.ZERO, BigDecimal.ZERO);
        var r = new CarteraCreditosResponse(LocalDate.now().minusMonths(2), LocalDate.now(), LocalDate.now(),
                "VIGENTE", new BigDecimal("3.0000"), List.of(fila), totales);
        when(servicio.carteraCreditos(LocalDate.now().minusMonths(2), LocalDate.now(), EstadoCredito.VIGENTE, null))
                .thenReturn(r);

        mvc.perform(get(CARTERA).param("desde", LocalDate.now().minusMonths(2).toString())
                        .param("hasta", LocalDate.now().toString()).param("estado", "VIGENTE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.creditos[0].numeroCredito").value("CRE-2026-000009"))
                .andExpect(jsonPath("$.totales.creditos").value(1));
        verify(servicio).carteraCreditos(LocalDate.now().minusMonths(2), LocalDate.now(), EstadoCredito.VIGENTE, null);
    }

    @Test
    void rechazaCarteraConEstadoAprobado() throws Exception {
        when(servicio.carteraCreditos(any(), any(), eq(EstadoCredito.APROBADO), any()))
                .thenThrow(new ReglaNegocioException("La cartera incluye créditos VIGENTE, VENCIDO o CANCELADO",
                        "estado"));

        mvc.perform(get(CARTERA).param("desde", LocalDate.now().minusMonths(1).toString())
                        .param("hasta", LocalDate.now().toString()).param("estado", "APROBADO"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.estado").value("La cartera incluye créditos VIGENTE, VENCIDO o CANCELADO"));
    }

    @Test
    void carteraDescargaPdf() throws Exception {
        var totales = new CarteraCreditosResponse.Totales(0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        var r = new CarteraCreditosResponse(LocalDate.now().minusMonths(1), LocalDate.now(), LocalDate.now(), null,
                new BigDecimal("3.0000"), List.of(), totales);
        when(servicio.carteraCreditos(any(), any(), any(), any())).thenReturn(r);

        byte[] pdf = mvc.perform(get(CARTERA).param("desde", LocalDate.now().minusMonths(1).toString())
                        .param("hasta", LocalDate.now().toString()).param("formato", "PDF"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=cartera-creditos.pdf"))
                .andReturn().getResponse().getContentAsByteArray();

        try (var documento = Loader.loadPDF(pdf)) {
            assertThat(new PDFTextStripper().getText(documento)).contains("Cartera de Créditos");
        }
    }
}
