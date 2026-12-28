package com.grupo06.cajaahorro.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.grupo06.cajaahorro.dto.CambioEstadoRegistroRequest;
import com.grupo06.cajaahorro.dto.TipoAportacionRequest;
import com.grupo06.cajaahorro.dto.TipoAportacionResponse;
import com.grupo06.cajaahorro.exception.ManejadorGlobalErrores;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.CategoriaAportacion;
import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.Periodicidad;
import com.grupo06.cajaahorro.service.TipoAportacionService;

/** RF-007: catálogo de tipos de aportación. */
class TipoAportacionControllerTest {

    private static final String JSON = """
            {"nombre":"Aporte mensual","categoria":"ORDINARIA","periodicidad":"MENSUAL","montoMinimo":10.00,
             "esMontoFijo":true,"permiteRetiro":false,"idCuentaContable":31}
            """;
    private static final TipoAportacionRequest SOLICITUD = new TipoAportacionRequest("Aporte mensual",
            CategoriaAportacion.ORDINARIA, Periodicidad.MENSUAL, new BigDecimal("10.00"), true, false, 31);

    private final TipoAportacionService servicio = mock(TipoAportacionService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new TipoAportacionController(servicio))
            .setControllerAdvice(new ManejadorGlobalErrores()).build();

    private static TipoAportacionResponse respuesta(EstadoRegistro estado) {
        return new TipoAportacionResponse(4, "Aporte mensual", CategoriaAportacion.ORDINARIA, Periodicidad.MENSUAL,
                new BigDecimal("10.00"), true, false, 31, "3.1.01", "Aportes de socios", estado);
    }

    @Test
    void creaUnTipoYResponde201ConSuCuentaContable() throws Exception {
        when(servicio.crear(SOLICITUD)).thenReturn(respuesta(EstadoRegistro.ACTIVO));

        mvc.perform(post("/api/tipos-aportacion").contentType(APPLICATION_JSON).content(JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idTipoAportacion").value(4))
                .andExpect(jsonPath("$.montoMinimo").value(10.00))
                .andExpect(jsonPath("$.esMontoFijo").value(true))
                .andExpect(jsonPath("$.codigoCuentaContable").value("3.1.01"));
    }

    @Test
    void exigeLosCamposObligatoriosSinLlamarAlServicio() throws Exception {
        mvc.perform(post("/api/tipos-aportacion").contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.nombre").value("El nombre es obligatorio"))
                .andExpect(jsonPath("$.campos.categoria").value("La categoría es obligatoria (INGRESO, ORDINARIA o EXTRAORDINARIA)"))
                .andExpect(jsonPath("$.campos.periodicidad").value("La periodicidad es obligatoria"))
                .andExpect(jsonPath("$.campos.montoMinimo").value("El monto mínimo es obligatorio"))
                .andExpect(jsonPath("$.campos.esMontoFijo").value("Indique si el monto es fijo"))
                .andExpect(jsonPath("$.campos.permiteRetiro").value("Indique si el tipo permite retiros"))
                .andExpect(jsonPath("$.campos.idCuentaContable").value("La cuenta contable es obligatoria"));
        verifyNoInteractions(servicio);
    }

    @Test
    void validaElMontoYElLargoDelNombre() throws Exception {
        mvc.perform(post("/api/tipos-aportacion").contentType(APPLICATION_JSON).content(JSON.replace("10.00", "-1")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.montoMinimo").value("El monto mínimo no puede ser negativo"));
        mvc.perform(post("/api/tipos-aportacion").contentType(APPLICATION_JSON).content(JSON.replace("10.00", "10.123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.montoMinimo").value("El monto admite hasta 2 decimales"));
        mvc.perform(post("/api/tipos-aportacion").contentType(APPLICATION_JSON)
                        .content(JSON.replace("Aporte mensual", "x".repeat(61))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.nombre").value("El nombre no puede superar 60 caracteres"));
        verifyNoInteractions(servicio);
    }

    @Test
    void rechazaUnaCategoriaQueNoExiste() throws Exception {
        mvc.perform(post("/api/tipos-aportacion").contentType(APPLICATION_JSON).content(JSON.replace("ORDINARIA", "VOLUNTARIA")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("El cuerpo de la solicitud no tiene un formato válido"));
        verifyNoInteractions(servicio);
    }

    @Test
    void filtraLosActivosSoloSiSeLoPide() throws Exception {
        when(servicio.listar(true)).thenReturn(List.of(respuesta(EstadoRegistro.ACTIVO)));
        when(servicio.listar(false)).thenReturn(List.of(respuesta(EstadoRegistro.ACTIVO), respuesta(EstadoRegistro.INACTIVO)));

        mvc.perform(get("/api/tipos-aportacion").param("soloActivos", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/tipos-aportacion"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].estado").value("INACTIVO"));
        verify(servicio).listar(true);
        verify(servicio).listar(false);
    }

    @Test
    void unFiltroQueNoEsBooleanoResponde400() throws Exception {
        mvc.perform(get("/api/tipos-aportacion").param("soloActivos", "quizas"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.soloActivos").value("Revise el formato o los valores permitidos"));
        verifyNoInteractions(servicio);
    }

    @Test
    void buscaUnTipoYResponde404SiNoExiste() throws Exception {
        when(servicio.buscarPorId(4)).thenReturn(respuesta(EstadoRegistro.ACTIVO));
        when(servicio.buscarPorId(99)).thenThrow(new RecursoNoEncontradoException("No existe un tipo de aportación con id 99"));

        mvc.perform(get("/api/tipos-aportacion/4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Aporte mensual"));
        mvc.perform(get("/api/tipos-aportacion/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("No existe un tipo de aportación con id 99"));
    }

    @Test
    void editarTambienValidaElMontoSinLlamarAlServicio() throws Exception {
        mvc.perform(put("/api/tipos-aportacion/4").contentType(APPLICATION_JSON).content(JSON.replace("10.00", "-5")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.montoMinimo").value("El monto mínimo no puede ser negativo"));
        verifyNoInteractions(servicio);
    }

    @Test
    void editarConUnaCuentaNoPermitidaResponde409() throws Exception {
        when(servicio.actualizar(4, SOLICITUD)).thenThrow(new ReglaNegocioException(
                "La cuenta contable debe ser de último nivel", "idCuentaContable"));

        mvc.perform(put("/api/tipos-aportacion/4").contentType(APPLICATION_JSON).content(JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.idCuentaContable").value("La cuenta contable debe ser de último nivel"));
    }

    @Test
    void editaYCambiaElEstado() throws Exception {
        when(servicio.actualizar(4, SOLICITUD)).thenReturn(respuesta(EstadoRegistro.ACTIVO));
        when(servicio.cambiarEstado(4, new CambioEstadoRegistroRequest(EstadoRegistro.INACTIVO)))
                .thenReturn(respuesta(EstadoRegistro.INACTIVO));

        mvc.perform(put("/api/tipos-aportacion/4").contentType(APPLICATION_JSON).content(JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idTipoAportacion").value(4));
        mvc.perform(patch("/api/tipos-aportacion/4/estado").contentType(APPLICATION_JSON).content("{\"estado\":\"INACTIVO\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("INACTIVO"));
    }
}
