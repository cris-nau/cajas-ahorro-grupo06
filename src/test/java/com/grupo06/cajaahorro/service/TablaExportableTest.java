package com.grupo06.cajaahorro.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import com.grupo06.cajaahorro.dto.LibroDiarioResponse;
import com.grupo06.cajaahorro.dto.LibroDiarioResponse.Linea;

import static org.assertj.core.api.Assertions.*;

class TablaExportableTest {
    private static final LocalDate DIA = LocalDate.of(2026, 12, 13);
    private static final String GLOSA = "Ahorro en dólares.  ".repeat(10);
    private static final String LARGA = "Í".repeat(200);
    private static final BigDecimal IMPORTE = new BigDecimal("9999999999.99");

    private TablaExportable tabla() {
        var entrada = new Linea(1L, DIA.atStartOfDay(), "DEPOSITO", GLOSA, "01",
                "Caja", IMPORTE, new BigDecimal("0.00"));
        var salida = new Linea(2L, DIA.atTime(23, 59), "REVERSO", LARGA, "02",
                "=Prueba", new BigDecimal("0.00"), IMPORTE);
        return LibroDiarioService.tabla(new LibroDiarioResponse(DIA, DIA,
                List.of(entrada, salida), IMPORTE, IMPORTE));
    }

    @Test
    void pdfConservaGlosasCuentasyTotales() throws IOException {
        try (var documento = Loader.loadPDF(tabla().pdf())) {
            String texto = new PDFTextStripper().getText(documento);
            assertThat(texto).contains("Libro Diario", "Totales", "=Prueba");
            assertThat(texto.replaceAll("\\s", "")).contains(GLOSA.replace(" ", ""), LARGA);
            assertThat(texto.split("9999999999\\.99", -1)).hasSize(5);
        }
    }

    @Test
    void repiteEncabezadosSinPerderFilas() throws IOException {
        var tabla = new TablaExportable("Título", "Período", List.of("Glosa", "Monto"),
                new int[]{70, 30}, Collections.nCopies(100, List.of("Un registro", IMPORTE)));
        try (var pdf = Loader.loadPDF(tabla.pdf())) {
            assertThat(pdf.getNumberOfPages()).isGreaterThan(1);
            String texto = new PDFTextStripper().getText(pdf);
            assertThat(texto.split("Glosa", -1)).hasSize(pdf.getNumberOfPages() + 1);
            assertThat(texto.split("Un registro", -1)).hasSize(101);
        }
    }

    @Test
    void excelConservaPrecisionYTrataLosTextosComoDatos() throws IOException {
        try (var libro = new XSSFWorkbook(new ByteArrayInputStream(tabla().xlsx()))) {
            var hoja = libro.getSheetAt(0);
            assertThat(hoja.getRow(3).getCell(3).getStringCellValue()).isEqualTo(GLOSA);
            assertThat(hoja.getRow(4).getCell(3).getStringCellValue()).isEqualTo(LARGA);
            assertThat(hoja.getRow(4).getCell(5).getStringCellValue()).isEqualTo("=Prueba");
            assertThat(hoja.getRow(3).getCell(6).getRawValue()).isEqualTo(IMPORTE.toPlainString());
            var totales = hoja.getRow(5);
            assertThat(totales.getCell(6).getRawValue()).isEqualTo(IMPORTE.toPlainString());
            assertThat(totales.getCell(7).getRawValue()).isEqualTo(IMPORTE.toPlainString());
        }
    }

    @Test
    void respetaCentavosAunqueElTotalSupereLaPrecisionNumericaDeExcel() throws IOException {
        var total = new BigDecimal("99999999999999.99");
        var tabla = new TablaExportable("Informe", "USD", List.of("Concepto", "Monto"),
                new int[]{50, 50}, List.of(List.of("Total", total)));
        try (var libro = new XSSFWorkbook(new ByteArrayInputStream(tabla.xlsx()))) {
            assertThat(libro.getSheetAt(0).getRow(3).getCell(1).getStringCellValue())
                    .isEqualTo(total.toPlainString());
        }
    }
}
