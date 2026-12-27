package com.grupo06.cajaahorro.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.grupo06.cajaahorro.dto.MovimientoRequest;
import com.grupo06.cajaahorro.dto.MovimientoResponse;
import com.grupo06.cajaahorro.exception.AccesoFinancieroException;
import com.grupo06.cajaahorro.exception.ManejadorGlobalErrores;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.TipoCuenta;
import com.grupo06.cajaahorro.model.TipoMovimiento;
import com.grupo06.cajaahorro.service.ServicioMovimiento;
import com.grupo06.cajaahorro.service.TablaExportable;

class MovimientoControllerTest {

    private static final String DEPOSITAR = "/api/movimientos/ahorros/depositos";
    private static final String COMPROBANTE = "/api/movimientos/comprobantes/88";
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final String JSON_VALIDO = """
            {"numeroCuenta":"CTA-1","monto":20.50,"concepto":"Ventanilla","idTipoAportacion":3,
             "periodo":"2026-11","confirmar":true}
            """;

    private final ServicioMovimiento servicio = mock(ServicioMovimiento.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new MovimientoController(servicio))
            .setControllerAdvice(new ManejadorGlobalErrores()).build();

    @ParameterizedTest
    @CsvSource({"ahorros/depositos,AHORRO_VISTA,DEPOSITO", "ahorros/retiros,AHORRO_VISTA,RETIRO",
            "aportaciones/depositos,APORTACION,DEPOSITO", "aportaciones/retiros,APORTACION,RETIRO"})
    void cadaRutaEjecutaSuOperacion(String ruta, TipoCuenta tipo, TipoMovimiento operacion) throws Exception {
        var esperado = new MovimientoRequest("CTA-1", new BigDecimal("20.50"), "Ventanilla", 3, "2026-11", true);
        when(servicio.procesar(tipo, operacion, esperado)).thenReturn(new MovimientoResponse("Ana Loja", "CTA-1",
                tipo, operacion, new BigDecimal("20.50"), new BigDecimal("520.50"), "Ventanilla", 3, "2026-11",
                LocalDateTime.of(2026, 12, 1, 9, 30), "88", 440L));

        mvc.perform(post("/api/movimientos/" + ruta).contentType(APPLICATION_JSON).content(JSON_VALIDO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipoCuenta").value(tipo.name()))
                .andExpect(jsonPath("$.operacion").value(operacion.name()))
                .andExpect(jsonPath("$.saldoPosterior").value(520.50))
                .andExpect(jsonPath("$.numeroComprobante").value("88"))
                .andExpect(jsonPath("$.numeroAsiento").value(440));
        verify(servicio).procesar(tipo, operacion, esperado);
        verifyNoMoreInteractions(servicio);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "\"CTA-1\"   | \"  \"      | numeroCuenta     | Indique el número de cuenta",
            "20.50       | 0           | monto            | El monto debe ser mayor que cero",
            "20.50       | -1          | monto            | El monto debe ser mayor que cero",
            "20.50       | 20.505      | monto            | El monto admite hasta 10 enteros y 2 decimales",
            "20.50       | null        | monto            | Indique el monto en USD",
            "\"2026-11\" | \"2026-13\" | periodo          | Indique el período en formato AAAA-MM",
            ":3          | :0          | idTipoAportacion | Indique un identificador de tipo positivo",
            "true        | null        | confirmar        | Indique si confirma la operación"})
    void rechazaDatosInvalidosSinLlamarAlServicio(String valido, String invalido, String campo, String mensaje)
            throws Exception {
        mvc.perform(post(DEPOSITAR).contentType(APPLICATION_JSON).content(JSON_VALIDO.replace(valido, invalido)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos." + campo).value(mensaje));
        verifyNoInteractions(servicio);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"true | \"true\"", "true | 1", ":3 | :3.99", "} | ''"})
    void noInterpretaConfirmacionesNiIdentificadoresAmbiguos(String valido, String ambiguo) throws Exception {
        mvc.perform(post(DEPOSITAR).contentType(APPLICATION_JSON).content(JSON_VALIDO.replace(valido, ambiguo)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("El cuerpo de la solicitud no tiene un formato válido"));
        verifyNoInteractions(servicio);
    }

    @Test
    void traduceLosErroresDelServicioASuEstadoHttp() throws Exception {
        when(servicio.procesar(any(), any(), any()))
                .thenThrow(new ReglaNegocioException("El retiro supera el límite diario acumulado", "monto"))
                .thenThrow(new RecursoNoEncontradoException("Cuenta no disponible"))
                .thenThrow(new AccesoFinancieroException(HttpStatus.FORBIDDEN, "Acceso denegado"));

        var solicitud = post("/api/movimientos/ahorros/retiros").contentType(APPLICATION_JSON).content(JSON_VALIDO);
        mvc.perform(solicitud).andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.monto").value("El retiro supera el límite diario acumulado"));
        mvc.perform(solicitud).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Cuenta no disponible"));
        mvc.perform(solicitud).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Acceso denegado"));
    }

    private static TablaExportable tabla() {
        return new TablaExportable("Comprobante", "N.º 88", List.of("Concepto", "Valor"), new int[]{30, 70},
                List.of(List.of("Monto USD", new BigDecimal("20.50"))));
    }

    @Test
    void descargaElComprobanteEnPdfPorDefecto() throws Exception {
        when(servicio.comprobante("88")).thenReturn(tabla());

        byte[] pdf = mvc.perform(get(COMPROBANTE)).andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=comprobante.pdf"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsByteArray();

        try (var documento = Loader.loadPDF(pdf)) {
            assertThat(new PDFTextStripper().getText(documento)).contains("88", "Monto USD", "20.50");
        }
    }

    @Test
    void descargaElComprobanteEnExcel() throws Exception {
        when(servicio.comprobante("88")).thenReturn(tabla());

        byte[] xlsx = mvc.perform(get(COMPROBANTE).param("formato", "XLSX")).andExpect(status().isOk())
                .andExpect(content().contentType(XLSX))
                .andExpect(header().string("Content-Disposition", "attachment; filename=comprobante.xlsx"))
                .andReturn().getResponse().getContentAsByteArray();

        try (var libro = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            var hoja = libro.getSheetAt(0);
            assertThat(hoja.getRow(hoja.getLastRowNum()).getCell(1).getNumericCellValue()).isEqualTo(20.50);
        }
    }

    @Test
    void rechazaUnFormatoDesconocidoYUnComprobanteInexistente() throws Exception {
        mvc.perform(get(COMPROBANTE).param("formato", "CSV")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.formato").value("Revise el formato o los valores permitidos"));
        verifyNoInteractions(servicio);

        when(servicio.comprobante("88")).thenThrow(new RecursoNoEncontradoException("Comprobante no disponible"));
        mvc.perform(get(COMPROBANTE)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Comprobante no disponible"));
    }
}
