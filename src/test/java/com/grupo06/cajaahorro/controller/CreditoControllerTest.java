package com.grupo06.cajaahorro.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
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
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.grupo06.cajaahorro.dto.*;
import com.grupo06.cajaahorro.exception.AccesoFinancieroException;
import com.grupo06.cajaahorro.exception.ManejadorGlobalErrores;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.EstadoCredito;
import com.grupo06.cajaahorro.model.EstadoSolicitud;
import com.grupo06.cajaahorro.model.FrecuenciaPago;
import com.grupo06.cajaahorro.model.ModalidadEntrega;
import com.grupo06.cajaahorro.service.ServicioCredito;
import com.grupo06.cajaahorro.service.TablaExportable;

/**
 * RF-013 a RF-017 a través del controlador: casos correctos, validación de @Valid y el mapeo de
 * excepciones del servicio a sus códigos HTTP (ManejadorGlobalErrores), sin Spring context.
 */
class CreditoControllerTest {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final String CEDULA = "1710034065";
    private static final String SOLICITAR = "/api/creditos/solicitudes";
    private static final String JSON_SOLICITUD = """
            {"cedula":"1710034065","monto":1000.00,"numeroCuotas":12,"frecuencia":"MENSUAL",
             "destino":"Capital de trabajo","cedulaGarante":null,"numeroCuentaGarantia":null}
            """;

    private final ServicioCredito servicio = mock(ServicioCredito.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new CreditoController(servicio))
            .setControllerAdvice(new ManejadorGlobalErrores()).build();

    private static SolicitudCreditoResponse solicitudResponse(EstadoSolicitud estado, String numeroCredito) {
        return new SolicitudCreditoResponse("SOL-2026-000007", CEDULA, "Ana Pérez", new BigDecimal("1000.00"),
                (short) 12, FrecuenciaPago.MENSUAL, "Capital de trabajo", null, null,
                LocalDateTime.of(2026, 12, 1, 9, 0), estado, estado == EstadoSolicitud.PENDIENTE_EVALUACION ? null
                        : "Cumple requisitos", estado == EstadoSolicitud.PENDIENTE_EVALUACION ? null
                        : LocalDateTime.of(2026, 12, 2, 10, 0), numeroCredito);
    }

    // ---------------------------------------------------------------- RF-013

    @Test
    void registrarCreaLaSolicitudPendiente() throws Exception {
        when(servicio.registrarSolicitud(any())).thenReturn(solicitudResponse(EstadoSolicitud.PENDIENTE_EVALUACION, null));

        mvc.perform(post(SOLICITAR).contentType(APPLICATION_JSON).content(JSON_SOLICITUD))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.numeroSolicitud").value("SOL-2026-000007"))
                .andExpect(jsonPath("$.estado").value("PENDIENTE_EVALUACION"))
                .andExpect(jsonPath("$.numeroCredito").doesNotExist());
        verify(servicio).registrarSolicitud(new SolicitudCreditoRequest(CEDULA, new BigDecimal("1000.00"), 12,
                FrecuenciaPago.MENSUAL, "Capital de trabajo", null, null));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "\"1710034065\" | \"1710034064\" | cedula       | La cédula no es válida: debe tener 10 dígitos y un dígito verificador correcto",
            "1000.00        | 0             | monto        | El monto debe ser mayor que cero",
            "1000.00        | -5            | monto        | El monto debe ser mayor que cero",
            "12              | 0             | numeroCuotas | Debe haber al menos una cuota",
            "12              | 361           | numeroCuotas | Se admiten hasta 360 cuotas",
            "\"Capital de trabajo\" | \"\"    | destino      | Indique el destino del crédito"})
    void rechazaDatosInvalidosSinLlamarAlServicio(String valido, String invalido, String campo, String mensaje)
            throws Exception {
        mvc.perform(post(SOLICITAR).contentType(APPLICATION_JSON).content(JSON_SOLICITUD.replace(valido, invalido)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos." + campo).value(mensaje));
        verifyNoInteractions(servicio);
    }

    @Test
    void solicitudesDelegaElFiltroOpcionalDeEstado() throws Exception {
        when(servicio.listarSolicitudes(EstadoSolicitud.PENDIENTE_EVALUACION))
                .thenReturn(List.of(solicitudResponse(EstadoSolicitud.PENDIENTE_EVALUACION, null)));

        mvc.perform(get(SOLICITAR).param("estado", "PENDIENTE_EVALUACION"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].numeroSolicitud").value("SOL-2026-000007"));
        verify(servicio).listarSolicitudes(EstadoSolicitud.PENDIENTE_EVALUACION);
    }

    // ---------------------------------------------------------------- RF-014 y RF-015

    @Test
    void evaluacionDevuelveLaInformacionParaElComite() throws Exception {
        var cuenta = new EvaluacionSolicitudResponse.CuentaSocio("CTA-1",
                com.grupo06.cajaahorro.model.TipoCuenta.AHORRO_VISTA, new BigDecimal("400.00"), BigDecimal.ZERO,
                com.grupo06.cajaahorro.model.EstadoCuenta.ACTIVA);
        var r = new EvaluacionSolicitudResponse(solicitudResponse(EstadoSolicitud.PENDIENTE_EVALUACION, null),
                new BigDecimal("15.0000"), new BigDecimal("400.00"), BigDecimal.ZERO, List.of(cuenta), List.of());
        when(servicio.evaluar("SOL-2026-000007")).thenReturn(r);

        mvc.perform(get(SOLICITAR + "/SOL-2026-000007/evaluacion"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tasaVigente").value(15.0))
                .andExpect(jsonPath("$.totalAhorros").value(400.00))
                .andExpect(jsonPath("$.cuentas[0].numeroCuenta").value("CTA-1"));
    }

    @Test
    void resolverDelegaLaDecisionAlServicio() throws Exception {
        when(servicio.resolver(eq("SOL-2026-000007"), any()))
                .thenReturn(solicitudResponse(EstadoSolicitud.APROBADO, "CRE-2026-000009"));

        mvc.perform(post(SOLICITAR + "/SOL-2026-000007/resolucion").contentType(APPLICATION_JSON)
                        .content("""
                                {"decision":"APROBADO","dictamen":"Cumple capacidad de pago","montoAprobado":null}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("APROBADO"))
                .andExpect(jsonPath("$.numeroCredito").value("CRE-2026-000009"));
        verify(servicio).resolver("SOL-2026-000007",
                new ResolucionSolicitudRequest(EstadoSolicitud.APROBADO, "Cumple capacidad de pago", null));
    }

    @Test
    void rechazaUnDictamenDemasiadoCorto() throws Exception {
        mvc.perform(post(SOLICITAR + "/SOL-2026-000007/resolucion").contentType(APPLICATION_JSON)
                        .content("""
                                {"decision":"APROBADO","dictamen":"corto","montoAprobado":null}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.dictamen").exists());
        verifyNoInteractions(servicio);
    }

    // ---------------------------------------------------------------- consultas

    @Test
    void listarFiltraPorCedulaYEstado() throws Exception {
        var c = new CreditoResponse("CRE-2026-000009", "SOL-2026-000007", CEDULA, "Ana Pérez",
                new BigDecimal("1000.00"), new BigDecimal("15.0000"), (short) 12, FrecuenciaPago.MENSUAL,
                LocalDate.now(), ModalidadEntrega.EFECTIVO, null, LocalDate.now(), new BigDecimal("1000.00"),
                EstadoCredito.VIGENTE, null);
        when(servicio.listar(CEDULA, EstadoCredito.VIGENTE)).thenReturn(List.of(c));

        mvc.perform(get("/api/creditos").param("cedula", CEDULA).param("estado", "VIGENTE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].numeroCredito").value("CRE-2026-000009"))
                .andExpect(jsonPath("$[0].estado").value("VIGENTE"));
        verify(servicio).listar(CEDULA, EstadoCredito.VIGENTE);
    }

    @Test
    void consultarDevuelveElCreditoConSusCuotas() throws Exception {
        var cuota = new CuotaResponse((short) 1, LocalDate.now(), new BigDecimal("80.00"), new BigDecimal("12.50"),
                new BigDecimal("92.50"), new BigDecimal("920.00"), com.grupo06.cajaahorro.model.EstadoCuota.PENDIENTE,
                null, null, null, null);
        var c = new CreditoResponse("CRE-2026-000009", "SOL-2026-000007", CEDULA, "Ana Pérez",
                new BigDecimal("1000.00"), new BigDecimal("15.0000"), (short) 12, FrecuenciaPago.MENSUAL,
                LocalDate.now(), ModalidadEntrega.EFECTIVO, null, LocalDate.now(), new BigDecimal("1000.00"),
                EstadoCredito.VIGENTE, List.of(cuota));
        when(servicio.consultar("CRE-2026-000009")).thenReturn(c);

        mvc.perform(get("/api/creditos/CRE-2026-000009"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cuotas.length()").value(1))
                .andExpect(jsonPath("$.cuotas[0].totalCuota").value(92.50));
    }

    private static TablaExportable tablaAmortizacion() {
        return new TablaExportable("Tabla de amortización CRE-2026-000009", "Ana Pérez · USD 1000.00",
                List.of("Cuota", "Vencimiento", "Capital", "Interés", "Total", "Saldo", "Estado"),
                new int[]{8, 16, 15, 15, 15, 16, 15},
                List.of(List.of("1", LocalDate.now().toString(), new BigDecimal("80.00"), new BigDecimal("12.50"),
                        new BigDecimal("92.50"), new BigDecimal("920.00"), "PENDIENTE")));
    }

    @Test
    void descargaLaTablaDeAmortizacionEnPdfPorDefecto() throws Exception {
        when(servicio.tablaExportable("CRE-2026-000009")).thenReturn(tablaAmortizacion());

        byte[] pdf = mvc.perform(get("/api/creditos/CRE-2026-000009/tabla-amortizacion"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=amortizacion-CRE-2026-000009.pdf"))
                .andReturn().getResponse().getContentAsByteArray();

        try (var documento = Loader.loadPDF(pdf)) {
            assertThat(new PDFTextStripper().getText(documento)).contains("CRE-2026-000009", "920.00");
        }
    }

    @Test
    void descargaLaTablaDeAmortizacionEnExcel() throws Exception {
        when(servicio.tablaExportable("CRE-2026-000009")).thenReturn(tablaAmortizacion());

        byte[] xlsx = mvc.perform(get("/api/creditos/CRE-2026-000009/tabla-amortizacion").param("formato", "XLSX"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(XLSX))
                .andExpect(header().string("Content-Disposition", "attachment; filename=amortizacion-CRE-2026-000009.xlsx"))
                .andReturn().getResponse().getContentAsByteArray();

        try (var libro = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            assertThat(libro.getSheetAt(0).getRow(3).getCell(0).getStringCellValue()).isEqualTo("1");
        }
    }

    @Test
    void laTablaPedidaComoJsonSeEntregaEnPdf() throws Exception {
        when(servicio.tablaExportable("CRE-2026-000009")).thenReturn(tablaAmortizacion());

        mvc.perform(get("/api/creditos/CRE-2026-000009/tabla-amortizacion").param("formato", "JSON"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"));
    }

    // ---------------------------------------------------------------- RF-016 y RF-017

    @Test
    void desembolsarDelegaAlServicio() throws Exception {
        var r = new DesembolsoResponse("CRE-2026-000009", "Ana Pérez", new BigDecimal("1000.00"),
                ModalidadEntrega.EFECTIVO, null, LocalDate.now(), LocalDate.now().plusMonths(1),
                new BigDecimal("92.50"), EstadoCredito.VIGENTE, 100L, "CRE-2026-000009");
        when(servicio.desembolsar(eq("CRE-2026-000009"), any())).thenReturn(r);

        mvc.perform(post("/api/creditos/CRE-2026-000009/desembolso").contentType(APPLICATION_JSON)
                        .content("""
                                {"modalidad":"EFECTIVO","numeroCuentaAhorro":null,"confirmar":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("VIGENTE"))
                .andExpect(jsonPath("$.numeroAsiento").value(100));
        verify(servicio).desembolsar("CRE-2026-000009",
                new DesembolsoRequest(ModalidadEntrega.EFECTIVO, null, true));
    }

    @Test
    void pagarDelegaAlServicio() throws Exception {
        var detalle = new PagoCuotasResponse.Detalle((short) 1, LocalDate.now(), new BigDecimal("80.00"),
                new BigDecimal("12.50"), 0, BigDecimal.ZERO, new BigDecimal("92.50"));
        var r = new PagoCuotasResponse("CRE-2026-000009", "Ana Pérez", LocalDate.now(), List.of(detalle),
                new BigDecimal("80.00"), new BigDecimal("12.50"), BigDecimal.ZERO, new BigDecimal("92.50"),
                new BigDecimal("920.00"), EstadoCredito.VIGENTE, "REC-200", 200L);
        when(servicio.pagar(eq("CRE-2026-000009"), any())).thenReturn(r);

        mvc.perform(post("/api/creditos/CRE-2026-000009/pagos").contentType(APPLICATION_JSON)
                        .content("""
                                {"cuotas":1,"confirmar":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numeroRecibo").value("REC-200"))
                .andExpect(jsonPath("$.totalPagado").value(92.50));
        verify(servicio).pagar("CRE-2026-000009", new PagoCuotasRequest(1, true));
    }

    // ---------------------------------------------------------------- errores

    @Test
    void traduceLosErroresDelServicioASuEstadoHttp() throws Exception {
        when(servicio.desembolsar(any(), any()))
                .thenThrow(new ReglaNegocioException("Solo se desembolsa una vez un crédito en estado APROBADO",
                        "numeroCredito"))
                .thenThrow(new RecursoNoEncontradoException("No existe el crédito CRE-2026-000099"))
                .thenThrow(new AccesoFinancieroException(HttpStatus.FORBIDDEN, "Acceso denegado"));
        var solicitud = post("/api/creditos/CRE-2026-000009/desembolso").contentType(APPLICATION_JSON)
                .content("""
                        {"modalidad":"EFECTIVO","numeroCuentaAhorro":null,"confirmar":true}
                        """);

        mvc.perform(solicitud).andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.numeroCredito").value("Solo se desembolsa una vez un crédito en estado APROBADO"));
        mvc.perform(solicitud).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("No existe el crédito CRE-2026-000099"));
        mvc.perform(solicitud).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Acceso denegado"));
    }
}
