package com.grupo06.cajaahorro.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.grupo06.cajaahorro.dto.CambioEstadoPerfilRequest;
import com.grupo06.cajaahorro.dto.PerfilRequest;
import com.grupo06.cajaahorro.dto.PerfilResponse;
import com.grupo06.cajaahorro.exception.ManejadorGlobalErrores;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.Accion;
import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.Modulo;
import com.grupo06.cajaahorro.service.PerfilService;

/** RF-002: perfiles con su matriz de permisos por módulo y acción. */
class PerfilControllerTest {

    private static final String JSON = """
            {"nombre":"Cajero","descripcion":"Ventanilla","permisos":{"SOCIOS":["CONSULTAR","REGISTRAR"]}}
            """;
    private static final PerfilRequest SOLICITUD = new PerfilRequest("Cajero", "Ventanilla",
            Map.of(Modulo.SOCIOS, Set.of(Accion.CONSULTAR, Accion.REGISTRAR)));

    private final PerfilService servicio = mock(PerfilService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new PerfilController(servicio))
            .setControllerAdvice(new ManejadorGlobalErrores()).build();

    private static PerfilResponse respuesta(EstadoRegistro estado) {
        Map<Modulo, Set<Accion>> permisos = new EnumMap<>(Modulo.class);
        permisos.put(Modulo.SOCIOS, EnumSet.of(Accion.CONSULTAR, Accion.REGISTRAR));
        return new PerfilResponse(6, "CAJERO", "Ventanilla", permisos, estado);
    }

    @Test
    void creaUnPerfilConSuMatrizYResponde201() throws Exception {
        when(servicio.crear(SOLICITUD)).thenReturn(respuesta(EstadoRegistro.ACTIVO));

        mvc.perform(post("/api/perfiles").contentType(APPLICATION_JSON).content(JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idPerfil").value(6))
                .andExpect(jsonPath("$.nombre").value("CAJERO"))
                .andExpect(jsonPath("$.permisos.SOCIOS", containsInAnyOrder("CONSULTAR", "REGISTRAR")))
                .andExpect(jsonPath("$.estado").value("ACTIVO"));
    }

    @Test
    void validaNombreDescripcionYPermisosSinLlamarAlServicio() throws Exception {
        String invalido = """
                {"nombre":"C4","descripcion":"%s","permisos":{}}
                """.formatted("x".repeat(201));

        mvc.perform(post("/api/perfiles").contentType(APPLICATION_JSON).content(invalido))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.nombre").value("El nombre debe tener de 3 a 50 letras (se admiten tildes y ñ)"))
                .andExpect(jsonPath("$.campos.descripcion").value("La descripción no puede superar 200 caracteres"))
                .andExpect(jsonPath("$.campos.permisos").value("Debe asignar al menos un permiso"));
        verifyNoInteractions(servicio);
    }

    @Test
    void rechazaModulosOAccionesQueNoExisten() throws Exception {
        mvc.perform(post("/api/perfiles").contentType(APPLICATION_JSON).content(JSON.replace("SOCIOS", "NOMINA")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("El cuerpo de la solicitud no tiene un formato válido"));
        mvc.perform(post("/api/perfiles").contentType(APPLICATION_JSON).content(JSON.replace("REGISTRAR", "BORRAR")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("El cuerpo de la solicitud no tiene un formato válido"));
        verifyNoInteractions(servicio);
    }

    @Test
    void entregaElCatalogoCompletoDeModulosYAcciones() throws Exception {
        // catalogo() no usa dependencias: se ejecuta el método real para no comprobar lo que el propio mock devuelve.
        when(servicio.catalogo()).thenCallRealMethod();

        mvc.perform(get("/api/perfiles/catalogo-permisos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modulos", contains("USUARIOS", "PARAMETROS", "PLAN_CUENTAS", "TIPOS_APORTACION",
                        "SOCIOS", "MOVIMIENTOS", "CREDITOS", "CONTABILIDAD", "REPORTES")))
                .andExpect(jsonPath("$.acciones", contains(
                        "CONSULTAR", "REGISTRAR", "EDITAR", "APROBAR", "REVERSAR", "EXPORTAR")));
    }

    @Test
    void listaYBuscaPerfiles() throws Exception {
        when(servicio.listar()).thenReturn(List.of(respuesta(EstadoRegistro.ACTIVO)));
        when(servicio.buscarPorId(6)).thenReturn(respuesta(EstadoRegistro.ACTIVO));

        mvc.perform(get("/api/perfiles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nombre").value("CAJERO"));
        mvc.perform(get("/api/perfiles/6"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.descripcion").value("Ventanilla"));
    }

    @Test
    void responde404SiElPerfilNoExiste() throws Exception {
        when(servicio.buscarPorId(99)).thenThrow(new RecursoNoEncontradoException("No existe un perfil con id 99"));

        mvc.perform(get("/api/perfiles/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("No existe un perfil con id 99"));
    }

    @Test
    void editaUnPerfilYRespondeConflictoSiElNombreYaExiste() throws Exception {
        when(servicio.actualizar(6, SOLICITUD)).thenReturn(respuesta(EstadoRegistro.ACTIVO));
        mvc.perform(put("/api/perfiles/6").contentType(APPLICATION_JSON).content(JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idPerfil").value(6));

        when(servicio.actualizar(7, SOLICITUD)).thenThrow(new ReglaNegocioException("Ya existe un perfil con ese nombre", "nombre"));
        mvc.perform(put("/api/perfiles/7").contentType(APPLICATION_JSON).content(JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.nombre").value("Ya existe un perfil con ese nombre"));
    }

    @Test
    void editarTambienValidaElPerfilSinLlamarAlServicio() throws Exception {
        mvc.perform(put("/api/perfiles/6").contentType(APPLICATION_JSON)
                        .content("{\"nombre\":\"Cajero\",\"permisos\":{}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.permisos").value("Debe asignar al menos un permiso"));
        verifyNoInteractions(servicio);
    }

    @Test
    void cambiaElEstadoSoloAActivoOInactivo() throws Exception {
        when(servicio.cambiarEstado(6, new CambioEstadoPerfilRequest(EstadoRegistro.INACTIVO)))
                .thenReturn(respuesta(EstadoRegistro.INACTIVO));

        mvc.perform(patch("/api/perfiles/6/estado").contentType(APPLICATION_JSON).content("{\"estado\":\"INACTIVO\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("INACTIVO"));
        // BLOQUEADO existe para usuarios, no para perfiles.
        mvc.perform(patch("/api/perfiles/6/estado").contentType(APPLICATION_JSON).content("{\"estado\":\"BLOQUEADO\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("El cuerpo de la solicitud no tiene un formato válido"));
        mvc.perform(patch("/api/perfiles/6/estado").contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.estado").value("El estado es obligatorio (ACTIVO o INACTIVO)"));
    }
}
