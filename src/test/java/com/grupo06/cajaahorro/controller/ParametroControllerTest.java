package com.grupo06.cajaahorro.controller;

import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.grupo06.cajaahorro.dto.ParametroRequest;
import com.grupo06.cajaahorro.dto.ParametroResponse;
import com.grupo06.cajaahorro.dto.ParametroVigenteResponse;
import com.grupo06.cajaahorro.exception.ManejadorGlobalErrores;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.CodigoParametro;
import com.grupo06.cajaahorro.service.ParametroService;

class ParametroControllerTest {

    private static final LocalDate ENERO = LocalDate.of(2027, 1, 1);
    private static final String JSON_VALIDO = """
            {"codigo":"LIMITE_DIARIO_RETIRO","valor":300.00,"fechaVigencia":"2027-01-01"}
            """;
    private static final ParametroRequest SOLICITUD =
            new ParametroRequest(CodigoParametro.LIMITE_DIARIO_RETIRO, new BigDecimal("300.00"), ENERO);

    private final ParametroService servicio = mock(ParametroService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ParametroController(servicio))
            .setControllerAdvice(new ManejadorGlobalErrores()).build();

    private static ParametroResponse version(int id, String valor, LocalDate desde) {
        return new ParametroResponse(id, "LIMITE_DIARIO_RETIRO", "Límite diario de retiro en ventanilla",
                new BigDecimal(valor), desde, 1);
    }

    private static ParametroVigenteResponse vigente(String valor) {
        return new ParametroVigenteResponse(CodigoParametro.LIMITE_DIARIO_RETIRO, "Límite diario de retiro en ventanilla",
                CodigoParametro.Unidad.USD, new BigDecimal(valor), LocalDate.of(2026, 1, 1),
                new BigDecimal("400.00"), ENERO);
    }

    @Test
    void registraUnValorConSuVigenciaYResponde201() throws Exception {
        when(servicio.registrar(SOLICITUD)).thenReturn(version(7, "300.00", ENERO));

        mvc.perform(post("/api/parametros").contentType(APPLICATION_JSON).content(JSON_VALIDO))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idParametro").value(7))
                .andExpect(jsonPath("$.valor").value(300.00))
                .andExpect(jsonPath("$.fechaVigencia").value("2027-01-01"));
    }

    @Test
    void exigeCodigoYValorYLimitaLosDecimales() throws Exception {
        mvc.perform(post("/api/parametros").contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.codigo").value("El código del parámetro es obligatorio"))
                .andExpect(jsonPath("$.campos.valor").value("El valor es obligatorio"));
        mvc.perform(post("/api/parametros").contentType(APPLICATION_JSON)
                .content(JSON_VALIDO.replace("300.00", "0.12345")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.valor").value("El valor admite hasta 8 enteros y 4 decimales"));
        verifyNoInteractions(servicio);
    }

    @Test
    void responde409CuandoElServicioRechazaLaVigencia() throws Exception {
        when(servicio.registrar(SOLICITUD))
                .thenThrow(new ReglaNegocioException("La vigencia no puede ser pasada", "fechaVigencia"));

        mvc.perform(post("/api/parametros").contentType(APPLICATION_JSON).content(JSON_VALIDO))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.fechaVigencia").value("La vigencia no puede ser pasada"));
    }

    @Test
    void listaLosVigentesDeHoyODeLaFechaIndicada() throws Exception {
        when(servicio.listarVigentes(null)).thenReturn(List.of(vigente("300.00")));
        when(servicio.listarVigentes(ENERO)).thenReturn(List.of(vigente("400.00")));

        mvc.perform(get("/api/parametros")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].valor").value(300.00))
                .andExpect(jsonPath("$[0].proximoDesde").value("2027-01-01"));
        mvc.perform(get("/api/parametros").param("fecha", "2027-01-01")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].valor").value(400.00));
    }

    @Test
    void consultaElValorVigenteDeUnParametro() throws Exception {
        when(servicio.vigente(CodigoParametro.LIMITE_DIARIO_RETIRO, ENERO)).thenReturn(vigente("400.00"));

        mvc.perform(get("/api/parametros/LIMITE_DIARIO_RETIRO/vigente").param("fecha", "2027-01-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value("LIMITE_DIARIO_RETIRO"))
                .andExpect(jsonPath("$.unidad").value("USD"))
                .andExpect(jsonPath("$.valor").value(400.00));
    }

    @Test
    void devuelveElHistorialEnElOrdenDelServicio() throws Exception {
        when(servicio.historial(CodigoParametro.LIMITE_DIARIO_RETIRO))
                .thenReturn(List.of(version(7, "400.00", ENERO), version(3, "300.00", LocalDate.of(2026, 1, 1))));

        mvc.perform(get("/api/parametros/LIMITE_DIARIO_RETIRO/historial")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idParametro").value(7))
                .andExpect(jsonPath("$[1].idParametro").value(3));
    }

    @Test
    void rechazaUnCodigoOUnaFechaInvalidosEnLaRuta() throws Exception {
        mvc.perform(get("/api/parametros/NO_EXISTE/vigente")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.codigo").value("Revise el formato o los valores permitidos"));
        mvc.perform(get("/api/parametros").param("fecha", "31-12-2026")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.fecha").value("Revise el formato o los valores permitidos"));
        verifyNoInteractions(servicio);
    }
}
