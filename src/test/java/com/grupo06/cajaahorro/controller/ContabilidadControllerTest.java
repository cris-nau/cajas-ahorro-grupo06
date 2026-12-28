package com.grupo06.cajaahorro.controller;

import static org.mockito.Mockito.*;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.grupo06.cajaahorro.dto.AsientoRequest;
import com.grupo06.cajaahorro.exception.ManejadorGlobalErrores;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.service.ServicioContable;
import java.math.BigDecimal;
import com.grupo06.cajaahorro.dto.CierreDiarioResponse;

class ContabilidadControllerTest {

    private final ServicioContable servicio = mock(ServicioContable.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ContabilidadController(servicio))
            .setControllerAdvice(new ManejadorGlobalErrores()).build();

    @Test
    void validaLaEscalaDeLasLineasAntesDeRegistrar() throws Exception {
        mvc.perform(post("/api/contabilidad/asientos").contentType(APPLICATION_JSON).content("""
                {"fecha":"2020-01-01","glosa":"Ingreso","lineas":[
                  {"idCuentaContable":1,"debe":1.001,"haber":0},
                  {"idCuentaContable":2,"debe":0,"haber":1.001}]}
                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("lineas[0].debe")));
        verifyNoInteractions(servicio);
    }

    @Test
    void permitePresentarUnAsientoAdministrativoYSolicitarSuReverso() throws Exception {
        mvc.perform(post("/api/contabilidad/asientos").contentType(APPLICATION_JSON).content("""
                {"fecha":"2020-01-01","glosa":"Ingreso","lineas":[
                  {"idCuentaContable":1,"debe":1.01,"haber":0},
                  {"idCuentaContable":2,"debe":0,"haber":1.01}]}
                """)).andExpect(status().isCreated());
        mvc.perform(post("/api/contabilidad/asientos/55/reverso")).andExpect(status().isCreated());
        verify(servicio).administrativo(any(AsientoRequest.class));
        verify(servicio).reversar(55L);
    }

    @Test
    void alertaDelDescuadreSinExponerLaTraza() throws Exception {
        when(servicio.cerrarDia(LocalDate.of(2020, 1, 1))).thenThrow(new ReglaNegocioException("Descuadre", "fecha"));
        mvc.perform(post("/api/contabilidad/cierre-diario").contentType(APPLICATION_JSON)
                .content("{\"fecha\":\"2020-01-01\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.fecha").value("Descuadre"))
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    @Test
    void cierraElDiaYDevuelveLosTotalesCuadrados() throws Exception {
        when(servicio.cerrarDia(LocalDate.of(2020, 1, 1)))
                .thenReturn(new CierreDiarioResponse(LocalDate.of(2020, 1, 1), new BigDecimal("150.25"), new BigDecimal("150.25")));

        mvc.perform(post("/api/contabilidad/cierre-diario").contentType(APPLICATION_JSON)
                .content("{\"fecha\":\"2020-01-01\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fecha").value("2020-01-01"))
                .andExpect(jsonPath("$.debe").value(150.25))
                .andExpect(jsonPath("$.haber").value(150.25));
        verify(servicio).cerrarDia(LocalDate.of(2020, 1, 1));
    }

    @Test
    void elCierreExigeUnaFechaQueNoSeaFutura() throws Exception {
        mvc.perform(post("/api/contabilidad/cierre-diario").contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.fecha").value("Indique la fecha de cierre"));
        mvc.perform(post("/api/contabilidad/cierre-diario").contentType(APPLICATION_JSON)
                .content("{\"fecha\":\"" + LocalDate.now().plusDays(1) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.fecha").value("No se puede cerrar una fecha futura"));
        verifyNoInteractions(servicio);
    }
}
