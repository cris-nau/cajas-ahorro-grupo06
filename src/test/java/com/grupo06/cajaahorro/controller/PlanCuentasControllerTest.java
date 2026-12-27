package com.grupo06.cajaahorro.controller;

import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.grupo06.cajaahorro.dto.CambioEstadoRegistroRequest;
import com.grupo06.cajaahorro.dto.PlanCuentasRequest;
import com.grupo06.cajaahorro.dto.PlanCuentasResponse;
import com.grupo06.cajaahorro.exception.ManejadorGlobalErrores;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.Naturaleza;
import com.grupo06.cajaahorro.service.PlanCuentasService;

class PlanCuentasControllerTest {

    private static final String JSON_VALIDO = """
            {"codigo":"1101","nombre":"Caja","idCuentaPadre":11,"idContrapartida":20}
            """;
    private static final PlanCuentasRequest SOLICITUD = new PlanCuentasRequest("1101", "Caja", null, 11, 20);

    private final PlanCuentasService servicio = mock(PlanCuentasService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new PlanCuentasController(servicio))
            .setControllerAdvice(new ManejadorGlobalErrores()).build();

    private static PlanCuentasResponse caja(EstadoRegistro estado) {
        return new PlanCuentasResponse(12, "1101", "Caja", 3, Naturaleza.ACTIVO, 11, "11", 20, "2101", estado, null);
    }

    @Test
    void creaUnaCuentaYResponde201() throws Exception {
        when(servicio.crear(SOLICITUD)).thenReturn(caja(EstadoRegistro.ACTIVO));

        mvc.perform(post("/api/plan-cuentas").contentType(APPLICATION_JSON).content(JSON_VALIDO))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idCuentaContable").value(12))
                .andExpect(jsonPath("$.naturaleza").value("ACTIVO"))
                .andExpect(jsonPath("$.codigoPadre").value("11"));
    }

    @ParameterizedTest
    @CsvSource({"1101,11-01,codigo,El código debe tener solo dígitos (máximo 20)",
            "1101,'',codigo,", "\"1101\",null,codigo,El código es obligatorio",
            "Caja,' ',nombre,El nombre es obligatorio"})
    void rechazaDatosInvalidosAlCrearYAlEditar(String valido, String invalido, String campo, String mensaje)
            throws Exception {
        String cuerpo = JSON_VALIDO.replace(valido, invalido);
        for (var solicitud : List.of(post("/api/plan-cuentas"), put("/api/plan-cuentas/12"))) {
            var respuesta = mvc.perform(solicitud.contentType(APPLICATION_JSON).content(cuerpo))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.campos." + campo).isNotEmpty());
            if (mensaje != null) {
                respuesta.andExpect(jsonPath("$.campos." + campo).value(mensaje));
            }
        }
        verifyNoInteractions(servicio);
    }

    @Test
    void listaTodasLasCuentasOAplicaLosFiltros() throws Exception {
        when(servicio.listar(null, false)).thenReturn(List.of(caja(EstadoRegistro.ACTIVO), caja(EstadoRegistro.INACTIVO)));
        when(servicio.listar(Naturaleza.ACTIVO, true)).thenReturn(List.of(caja(EstadoRegistro.ACTIVO)));

        mvc.perform(get("/api/plan-cuentas")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/api/plan-cuentas").param("naturaleza", "ACTIVO").param("soloActivas", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].estado").value("ACTIVO"));
    }

    @Test
    void rechazaUnaNaturalezaDesconocida() throws Exception {
        mvc.perform(get("/api/plan-cuentas").param("naturaleza", "OTRA")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.naturaleza").value("Revise el formato o los valores permitidos"));
        verifyNoInteractions(servicio);
    }

    @Test
    void elArbolAnidaLasSubcuentas() throws Exception {
        when(servicio.arbol()).thenReturn(List.of(new PlanCuentasResponse(1, "1", "Activo", 1, Naturaleza.ACTIVO,
                null, null, null, null, EstadoRegistro.ACTIVO, List.of(caja(EstadoRegistro.ACTIVO)))));

        mvc.perform(get("/api/plan-cuentas/arbol")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].codigo").value("1"))
                .andExpect(jsonPath("$[0].subcuentas[0].codigo").value("1101"));
    }

    @Test
    void consultaPorIdYResponde404SiNoExiste() throws Exception {
        when(servicio.buscarPorId(12)).thenReturn(caja(EstadoRegistro.ACTIVO));
        when(servicio.buscarPorId(99)).thenThrow(new RecursoNoEncontradoException("No existe la cuenta 99"));

        mvc.perform(get("/api/plan-cuentas/12")).andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Caja"));
        mvc.perform(get("/api/plan-cuentas/99")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("No existe la cuenta 99"));
    }

    @Test
    void editaLaCuentaDeLaRuta() throws Exception {
        when(servicio.actualizar(12, SOLICITUD)).thenReturn(caja(EstadoRegistro.ACTIVO));

        mvc.perform(put("/api/plan-cuentas/12").contentType(APPLICATION_JSON).content(JSON_VALIDO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idCuentaContable").value(12));
        verify(servicio).actualizar(12, SOLICITUD);
    }

    @Test
    void inactivaUnaCuentaYExigeElEstado() throws Exception {
        when(servicio.cambiarEstado(12, new CambioEstadoRegistroRequest(EstadoRegistro.INACTIVO)))
                .thenReturn(caja(EstadoRegistro.INACTIVO));

        mvc.perform(patch("/api/plan-cuentas/12/estado").contentType(APPLICATION_JSON)
                .content("{\"estado\":\"INACTIVO\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("INACTIVO"));
        clearInvocations(servicio);
        mvc.perform(patch("/api/plan-cuentas/12/estado").contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.estado").value("El estado es obligatorio (ACTIVO o INACTIVO)"));
        verifyNoInteractions(servicio);
    }

    @Test
    void eliminaUnaCuentaSinUsoYResponde409SiEstaEnUso() throws Exception {
        doThrow(new ReglaNegocioException("La cuenta tiene asientos registrados")).when(servicio).eliminar(13);

        mvc.perform(delete("/api/plan-cuentas/12")).andExpect(status().isNoContent())
                .andExpect(content().string(""));
        verify(servicio).eliminar(12);
        mvc.perform(delete("/api/plan-cuentas/13")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("La cuenta tiene asientos registrados"));
    }
}
