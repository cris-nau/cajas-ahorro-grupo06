package com.grupo06.cajaahorro.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.grupo06.cajaahorro.dto.FiltroLibroDiario;
import com.grupo06.cajaahorro.dto.FiltroLibroDiario.Formato;
import com.grupo06.cajaahorro.dto.FiltroLibroDiario.Tipo;
import com.grupo06.cajaahorro.dto.LibroDiarioResponse;
import com.grupo06.cajaahorro.dto.LibroDiarioResponse.Linea;
import com.grupo06.cajaahorro.exception.ManejadorGlobalErrores;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.service.LibroDiarioService;

class LibroDiarioControllerTest {

    private static final LocalDate DESDE = LocalDate.of(2026, 12, 1);
    private static final LocalDate HASTA = LocalDate.of(2026, 12, 31);
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final LibroDiarioService servicio = mock(LibroDiarioService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new LibroDiarioController(servicio))
            .setControllerAdvice(new ManejadorGlobalErrores()).build();

    private static MockHttpServletRequestBuilder diciembre() {
        return get("/api/reportes/libro-diario").param("desde", "2026-12-01").param("hasta", "2026-12-31");
    }

    private static LibroDiarioResponse diario() {
        var fecha = LocalDateTime.of(2026, 12, 1, 9, 30);
        return new LibroDiarioResponse(DESDE, HASTA, List.of(
                new Linea(440L, fecha, "DEPOSITO", "Ahorro", "1101", "Caja", new BigDecimal("17.55"), new BigDecimal("0.00")),
                new Linea(440L, fecha, "DEPOSITO", "Ahorro", "2101", "Ahorros", new BigDecimal("0.00"), new BigDecimal("17.55"))),
                new BigDecimal("17.55"), new BigDecimal("17.55"));
    }

    @Test
    void consultaEnJsonPorDefectoConSusTotales() throws Exception {
        when(servicio.consultar(new FiltroLibroDiario(DESDE, HASTA, null, null, Formato.JSON))).thenReturn(diario());

        mvc.perform(diciembre()).andExpect(status().isOk())
                .andExpect(content().contentType("application/json"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().doesNotExist("Content-Disposition"))
                .andExpect(jsonPath("$.lineas.length()").value(2))
                .andExpect(jsonPath("$.lineas[0].nombre").value("Caja"))
                .andExpect(jsonPath("$.totalDebe").value(17.55))
                .andExpect(jsonPath("$.totalHaber").value(17.55));
    }

    @Test
    void trasladaTodosLosFiltrosYDescargaElExcel() throws Exception {
        var filtro = new FiltroLibroDiario(DESDE, HASTA, 2, Tipo.DEPOSITO, Formato.XLSX);
        when(servicio.consultar(filtro)).thenReturn(new LibroDiarioResponse(DESDE, HASTA, diario().lineas().subList(0, 1),
                new BigDecimal("17.55"), new BigDecimal("0.00")));

        byte[] xlsx = mvc.perform(diciembre().param("idCuentaContable", "2").param("tipo", "DEPOSITO")
                .param("formato", "XLSX")).andExpect(status().isOk())
                .andExpect(content().contentType(XLSX))
                .andExpect(header().string("Content-Disposition", "attachment; filename=libro-diario.xlsx"))
                .andReturn().getResponse().getContentAsByteArray();

        verify(servicio).consultar(filtro);
        try (var libro = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            var hoja = libro.getSheetAt(0);
            var totales = hoja.getRow(hoja.getLastRowNum());
            assertThat(totales.getCell(0).getStringCellValue()).isEqualTo("Totales");
            assertThat(totales.getCell(6).getNumericCellValue()).isEqualTo(17.55);
            assertThat(totales.getCell(7).getNumericCellValue()).isZero();
        }
    }

    @Test
    void descargaElPdfConLasLineasYLosTotales() throws Exception {
        when(servicio.consultar(new FiltroLibroDiario(DESDE, HASTA, null, null, Formato.PDF))).thenReturn(diario());

        byte[] pdf = mvc.perform(diciembre().param("formato", "PDF")).andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=libro-diario.pdf"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsByteArray();

        try (var documento = Loader.loadPDF(pdf)) {
            assertThat(new PDFTextStripper().getText(documento)).contains("Libro Diario", "Caja", "Totales", "17.55");
        }
    }

    @Test
    void exigeLasDosFechas() throws Exception {
        mvc.perform(get("/api/reportes/libro-diario")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.desde").value("Indique la fecha inicial"))
                .andExpect(jsonPath("$.campos.hasta").value("Indique la fecha final"));
        verifyNoInteractions(servicio);
    }

    @ParameterizedTest
    @CsvSource({"idCuentaContable,0,El identificador de la cuenta debe ser positivo",
            "idCuentaContable,abc,Revise el formato o los valores permitidos",
            "tipo,OTRO,Revise el formato o los valores permitidos",
            "formato,CSV,Revise el formato o los valores permitidos"})
    void rechazaFiltrosInvalidosSinConsultar(String filtro, String valor, String mensaje) throws Exception {
        mvc.perform(diciembre().param(filtro, valor)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos." + filtro).value(mensaje));
        verifyNoInteractions(servicio);
    }

    @Test
    void responde409ConElRangoInvertido() throws Exception {
        when(servicio.consultar(any())).thenThrow(new ReglaNegocioException("La fecha final debe ser posterior", "hasta"));

        mvc.perform(diciembre()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.hasta").value("La fecha final debe ser posterior"));
    }
}
