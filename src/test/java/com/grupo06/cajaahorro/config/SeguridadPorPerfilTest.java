package com.grupo06.cajaahorro.config;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.grupo06.cajaahorro.controller.AutenticacionController;
import com.grupo06.cajaahorro.controller.PerfilController;
import com.grupo06.cajaahorro.controller.SocioController;
import com.grupo06.cajaahorro.controller.UsuarioController;
import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.EstadoUsuario;
import com.grupo06.cajaahorro.model.Perfil;
import com.grupo06.cajaahorro.model.Usuario;
import com.grupo06.cajaahorro.service.AutenticacionService;
import com.grupo06.cajaahorro.service.PerfilService;
import com.grupo06.cajaahorro.service.SocioService;
import com.grupo06.cajaahorro.service.TokenService;
import com.grupo06.cajaahorro.service.UsuarioActual;
import com.grupo06.cajaahorro.service.UsuarioService;

/**
 * Criterio de aceptación de RF-002 y RNF-SEG-02: un Cajero recibe HTTP 403 en Configuración.
 * Usa el filtro de seguridad real y tokens firmados por TokenService con la matriz de PerfilesBase;
 * los servicios se reemplazan por simulaciones, así que no necesita base de datos.
 */
@WebMvcTest(controllers = { UsuarioController.class, PerfilController.class, SocioController.class,
        AutenticacionController.class })
@Import({ SecurityConfig.class, JwtConfig.class, RespuestasSeguridad.class, TokenService.class, UsuarioActual.class })
class SeguridadPorPerfilTest {

    private static final String JSON_PERFIL = """
            {"nombre":"Prueba","permisos":{"SOCIOS":["CONSULTAR"]}}""";

    @Autowired
    MockMvc mvc;

    @Autowired
    TokenService tokenService;

    @MockitoBean
    UsuarioService usuarioService;
    @MockitoBean
    PerfilService perfilService;
    @MockitoBean
    SocioService socioService;
    @MockitoBean
    AutenticacionService autenticacionService;

    // ---------- Cajero: 403 en todo Configuración ----------

    @Test
    void cajeroRecibe403AlListarUsuarios() throws Exception {
        mvc.perform(como(PerfilesBase.CAJERO, get("/api/usuarios")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.estado").value(403))
                .andExpect(jsonPath("$.error").value(RespuestasSeguridad.MENSAJE_403));
    }

    @Test
    void cajeroRecibe403AlCrearPerfiles() throws Exception {
        mvc.perform(como(PerfilesBase.CAJERO, post("/api/perfiles")
                        .contentType(MediaType.APPLICATION_JSON).content(JSON_PERFIL)))
                .andExpect(status().isForbidden());
    }

    @Test
    void cajeroRecibe403EnParametrosYPlanDeCuentas() throws Exception {
        mvc.perform(como(PerfilesBase.CAJERO, get("/api/parametros"))).andExpect(status().isForbidden());
        mvc.perform(como(PerfilesBase.CAJERO, post("/api/parametros"))).andExpect(status().isForbidden());
        mvc.perform(como(PerfilesBase.CAJERO, get("/api/plan-cuentas"))).andExpect(status().isForbidden());
        mvc.perform(como(PerfilesBase.CAJERO, put("/api/plan-cuentas/1"))).andExpect(status().isForbidden());
    }

    @Test
    void cajeroPuedeVerTiposDeAportacionPeroNoEditarlos() throws Exception {
        mvc.perform(como(PerfilesBase.CAJERO, post("/api/tipos-aportacion"))).andExpect(status().isForbidden());
        mvc.perform(como(PerfilesBase.CAJERO, patch("/api/tipos-aportacion/1/estado")))
                .andExpect(status().isForbidden());
    }

    @Test
    void cajeroSiAccedeASocios() throws Exception {
        mvc.perform(como(PerfilesBase.CAJERO, get("/api/socios"))).andExpect(status().isOk());
    }

    // ---------- Otros perfiles ----------

    @Test
    void administradorAccedeAUsuariosYPerfiles() throws Exception {
        mvc.perform(como(PerfilesBase.ADMINISTRADOR, get("/api/usuarios"))).andExpect(status().isOk());
        mvc.perform(como(PerfilesBase.ADMINISTRADOR, get("/api/perfiles"))).andExpect(status().isOk());
    }

    @Test
    void administradorNoRegistraSocios() throws Exception {
        mvc.perform(como(PerfilesBase.ADMINISTRADOR, post("/api/socios")
                        .contentType(MediaType.APPLICATION_JSON).content("{}")))
                .andExpect(status().isForbidden());
    }

    @Test
    void comiteYContadorRecibe403EnUsuarios() throws Exception {
        mvc.perform(como(PerfilesBase.COMITE_CREDITO, get("/api/usuarios"))).andExpect(status().isForbidden());
        mvc.perform(como(PerfilesBase.CONTADOR, get("/api/usuarios"))).andExpect(status().isForbidden());
    }

    // ---------- Sin sesión: 401 ----------

    @Test
    void sinTokenRecibe401EnEspanol() throws Exception {
        mvc.perform(get("/api/usuarios"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.estado").value(401))
                .andExpect(jsonPath("$.error").value(containsString("Debe iniciar sesión")));
    }

    @Test
    void tokenAlteradoRecibe401() throws Exception {
        String token = tokenDe(PerfilesBase.ADMINISTRADOR);
        String alterado = token.substring(0, token.length() - 4) + "AAAA";
        mvc.perform(get("/api/usuarios").header("Authorization", "Bearer " + alterado))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginEsPublico() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombreUsuario\":\"admin\",\"clave\":\"Admin2026\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void yoDevuelveLosPermisosDelToken() throws Exception {
        mvc.perform(como(PerfilesBase.CAJERO, get("/api/auth/yo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.perfil").value(PerfilesBase.CAJERO))
                .andExpect(jsonPath("$.idUsuario").value(7));
    }

    // ---------- Hallazgo 10: errores de ruta en español, no 500 ----------

    @Test
    void unaRutaInexistenteResponde404() throws Exception {
        mvc.perform(como(PerfilesBase.ADMINISTRADOR, get("/api/usuarios/1/inexistente")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("La ruta solicitada no existe"));
    }

    @Test
    void unMetodoNoPermitidoResponde405() throws Exception {
        mvc.perform(como(PerfilesBase.ADMINISTRADOR, org.springframework.test.web.servlet.request
                        .MockMvcRequestBuilders.delete("/api/usuarios/1")))
                .andExpect(status().isMethodNotAllowed());
    }

    // ---------- Apoyo ----------

    private MockHttpServletRequestBuilder como(String perfil, MockHttpServletRequestBuilder peticion) {
        return peticion.header("Authorization", "Bearer " + tokenDe(perfil));
    }

    private String tokenDe(String nombrePerfil) {
        Perfil perfil = new Perfil();
        perfil.setNombre(nombrePerfil);
        perfil.asignarMatriz(PerfilesBase.buscar(nombrePerfil).permisos());
        perfil.setEstado(EstadoRegistro.ACTIVO);
        Usuario u = new Usuario();
        u.setIdUsuario(7);
        u.setNombreUsuario(nombrePerfil.toLowerCase());
        u.setPerfil(perfil);
        u.setEstado(EstadoUsuario.ACTIVO);
        u.setFechaCreacion(LocalDateTime.now());
        return tokenService.emitir(u).valor();
    }
}
