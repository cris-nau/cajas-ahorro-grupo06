package com.grupo06.cajaahorro.controller;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.grupo06.cajaahorro.dto.CambioEstadoUsuarioRequest;
import com.grupo06.cajaahorro.dto.RestablecerClaveRequest;
import com.grupo06.cajaahorro.dto.UsuarioCrearRequest;
import com.grupo06.cajaahorro.dto.UsuarioEditarRequest;
import com.grupo06.cajaahorro.dto.UsuarioResponse;
import com.grupo06.cajaahorro.dto.validacion.PoliticaClave;
import com.grupo06.cajaahorro.exception.ManejadorGlobalErrores;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.EstadoUsuario;
import com.grupo06.cajaahorro.service.UsuarioService;

/** RF-001: rutas, validación de los DTO y respuestas de error de la gestión de usuarios. */
class UsuarioControllerTest {

    private static final String CLAVE = "Temporal2026";
    private static final String JSON_CREAR = """
            {"nombres":"Ana Loja","cedula":"1710034065","nombreUsuario":"aloja","correo":"aloja@caja.ec",
             "idPerfil":2,"claveTemporal":"Temporal2026"}
            """;
    private static final String JSON_EDITAR = """
            {"nombres":"Ana Loja","cedula":"1710034065","nombreUsuario":"aloja","correo":"aloja@caja.ec","idPerfil":3}
            """;
    private static final UsuarioCrearRequest CREAR =
            new UsuarioCrearRequest("Ana Loja", "1710034065", "aloja", "aloja@caja.ec", 2, CLAVE);
    private static final UsuarioEditarRequest EDITAR =
            new UsuarioEditarRequest("Ana Loja", "1710034065", "aloja", "aloja@caja.ec", 3);

    private final UsuarioService servicio = mock(UsuarioService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new UsuarioController(servicio))
            .setControllerAdvice(new ManejadorGlobalErrores()).build();

    private static UsuarioResponse respuesta(EstadoUsuario estado) {
        return new UsuarioResponse(5, "Ana Loja", "1710034065", "aloja", "aloja@caja.ec", 2, "CAJERO", estado,
                0, null, LocalDateTime.of(2026, 1, 5, 8, 0));
    }

    @Test
    void creaUnUsuarioYResponde201SinDevolverLaClave() throws Exception {
        when(servicio.crear(CREAR)).thenReturn(respuesta(EstadoUsuario.ACTIVO));

        mvc.perform(post("/api/usuarios").contentType(APPLICATION_JSON).content(JSON_CREAR))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idUsuario").value(5))
                .andExpect(jsonPath("$.perfil").value("CAJERO"))
                .andExpect(jsonPath("$.estado").value("ACTIVO"))
                .andExpect(jsonPath("$.claveTemporal").doesNotExist())
                .andExpect(jsonPath("$.claveHash").doesNotExist())
                .andExpect(content().string(not(containsString(CLAVE))));
    }

    @Test
    void rechazaDatosConFormatoInvalidoSinLlamarAlServicio() throws Exception {
        String invalido = JSON_CREAR.replace("1710034065", "1710034064").replace("\"aloja\"", "\"ab\"")
                .replace("aloja@caja.ec", "no-es-correo").replace("Temporal2026", "solotexto");

        mvc.perform(post("/api/usuarios").contentType(APPLICATION_JSON).content(invalido))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Hay datos inválidos en la solicitud"))
                .andExpect(jsonPath("$.campos.cedula")
                        .value("La cédula no es válida: debe tener 10 dígitos y un dígito verificador correcto"))
                .andExpect(jsonPath("$.campos.nombreUsuario").value(
                        "El nombre de usuario debe tener de 4 a 30 caracteres: letras, números, punto, guion o guion bajo"))
                .andExpect(jsonPath("$.campos.correo").value("El correo no tiene un formato válido"))
                .andExpect(jsonPath("$.campos.claveTemporal").value(PoliticaClave.MENSAJE));
        verifyNoInteractions(servicio);
    }

    @Test
    void exigeLosCamposObligatorios() throws Exception {
        mvc.perform(post("/api/usuarios").contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.nombres").value("Los nombres son obligatorios"))
                .andExpect(jsonPath("$.campos.cedula").value("La cédula es obligatoria"))
                .andExpect(jsonPath("$.campos.nombreUsuario").value("El nombre de usuario es obligatorio"))
                .andExpect(jsonPath("$.campos.correo").value("El correo es obligatorio"))
                .andExpect(jsonPath("$.campos.idPerfil").value("El perfil es obligatorio"))
                .andExpect(jsonPath("$.campos.claveTemporal").value("La clave temporal es obligatoria"));
        verifyNoInteractions(servicio);
    }

    @Test
    void respondeConflictoSiElServicioDetectaUnDuplicado() throws Exception {
        when(servicio.crear(CREAR)).thenThrow(new ReglaNegocioException("El correo ya está registrado para otro usuario", "correo"));

        mvc.perform(post("/api/usuarios").contentType(APPLICATION_JSON).content(JSON_CREAR))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("El correo ya está registrado para otro usuario"))
                .andExpect(jsonPath("$.campos.correo").value("El correo ya está registrado para otro usuario"));
    }

    @Test
    void listaYBuscaUsuarios() throws Exception {
        when(servicio.listar()).thenReturn(List.of(respuesta(EstadoUsuario.ACTIVO)));
        when(servicio.buscarPorId(5)).thenReturn(respuesta(EstadoUsuario.ACTIVO));

        mvc.perform(get("/api/usuarios"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].nombreUsuario").value("aloja"));
        mvc.perform(get("/api/usuarios/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correo").value("aloja@caja.ec"));
    }

    @Test
    void responde404SiElUsuarioNoExiste() throws Exception {
        when(servicio.buscarPorId(99)).thenThrow(new RecursoNoEncontradoException("No existe un usuario con id 99"));

        mvc.perform(get("/api/usuarios/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.estado").value(404))
                .andExpect(jsonPath("$.error").value("No existe un usuario con id 99"));
    }

    @Test
    void unIdQueNoEsNumeroResponde400() throws Exception {
        mvc.perform(get("/api/usuarios/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.id").value("Revise el formato o los valores permitidos"));
        verifyNoInteractions(servicio);
    }

    @Test
    void losUsuariosNoSeEliminan() throws Exception {
        mvc.perform(delete("/api/usuarios/5"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error").value("La ruta no admite el método DELETE"));
        verifyNoInteractions(servicio);
    }

    @Test
    void editaUnUsuario() throws Exception {
        when(servicio.actualizar(5, EDITAR)).thenReturn(respuesta(EstadoUsuario.ACTIVO));

        mvc.perform(put("/api/usuarios/5").contentType(APPLICATION_JSON).content(JSON_EDITAR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idUsuario").value(5));
        verify(servicio).actualizar(5, EDITAR);
    }

    @Test
    void editarTambienValidaLosDatosSinLlamarAlServicio() throws Exception {
        mvc.perform(put("/api/usuarios/5").contentType(APPLICATION_JSON)
                        .content(JSON_EDITAR.replace("aloja@caja.ec", "no-es-correo").replace(",\"idPerfil\":3", "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.correo").value("El correo no tiene un formato válido"))
                .andExpect(jsonPath("$.campos.idPerfil").value("El perfil es obligatorio"));
        verifyNoInteractions(servicio);
    }

    @Test
    void editarSuPropioPerfilResponde409() throws Exception {
        when(servicio.actualizar(5, EDITAR)).thenThrow(new ReglaNegocioException("No puede cambiar su propio perfil", "idPerfil"));

        mvc.perform(put("/api/usuarios/5").contentType(APPLICATION_JSON).content(JSON_EDITAR))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.idPerfil").value("No puede cambiar su propio perfil"));
    }

    @Test
    void cambiaElEstado() throws Exception {
        when(servicio.cambiarEstado(5, new CambioEstadoUsuarioRequest(EstadoUsuario.BLOQUEADO)))
                .thenReturn(respuesta(EstadoUsuario.BLOQUEADO));

        mvc.perform(patch("/api/usuarios/5/estado").contentType(APPLICATION_JSON).content("{\"estado\":\"BLOQUEADO\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("BLOQUEADO"));
    }

    @Test
    void elEstadoEsObligatorioYDebeExistir() throws Exception {
        mvc.perform(patch("/api/usuarios/5/estado").contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.estado").value("El estado es obligatorio (ACTIVO, INACTIVO o BLOQUEADO)"));
        mvc.perform(patch("/api/usuarios/5/estado").contentType(APPLICATION_JSON).content("{\"estado\":\"ELIMINADO\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("El cuerpo de la solicitud no tiene un formato válido"));
        verifyNoInteractions(servicio);
    }

    @Test
    void desbloqueaUnUsuario() throws Exception {
        when(servicio.desbloquear(5)).thenReturn(respuesta(EstadoUsuario.ACTIVO));

        mvc.perform(patch("/api/usuarios/5/desbloqueo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intentosFallidos").value(0));
        verify(servicio).desbloquear(5);
    }

    @Test
    void asignaUnaClaveTemporalQueCumplaLaPolitica() throws Exception {
        when(servicio.restablecerClave(5, new RestablecerClaveRequest("Nueva2026x"))).thenReturn(respuesta(EstadoUsuario.ACTIVO));

        mvc.perform(patch("/api/usuarios/5/clave").contentType(APPLICATION_JSON).content("{\"claveTemporal\":\"Nueva2026x\"}"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Nueva2026x"))));
        verify(servicio).restablecerClave(5, new RestablecerClaveRequest("Nueva2026x"));
    }

    @Test
    void rechazaUnaClaveTemporalDebil() throws Exception {
        mvc.perform(patch("/api/usuarios/5/clave").contentType(APPLICATION_JSON).content("{\"claveTemporal\":\"12345678\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.claveTemporal").value(PoliticaClave.MENSAJE));
        verifyNoInteractions(servicio);
    }
}
