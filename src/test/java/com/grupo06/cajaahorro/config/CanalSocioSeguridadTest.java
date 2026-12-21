package com.grupo06.cajaahorro.config;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.grupo06.cajaahorro.controller.AutenticacionController;
import com.grupo06.cajaahorro.controller.ConsultaSaldoController;
import com.grupo06.cajaahorro.controller.CredencialSocioController;
import com.grupo06.cajaahorro.controller.UsuarioController;
import com.grupo06.cajaahorro.dto.ConsultaSaldoResponse;
import com.grupo06.cajaahorro.dto.CredencialSocioResponse;
import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.EstadoUsuario;
import com.grupo06.cajaahorro.model.Perfil;
import com.grupo06.cajaahorro.model.Socio;
import com.grupo06.cajaahorro.model.Usuario;
import com.grupo06.cajaahorro.service.AutenticacionService;
import com.grupo06.cajaahorro.service.CredencialSocioService;
import com.grupo06.cajaahorro.service.ServicioWebConsulta;
import com.grupo06.cajaahorro.service.TokenService;
import com.grupo06.cajaahorro.service.UsuarioActual;
import com.grupo06.cajaahorro.service.UsuarioService;

/**
 * RF-012 y RNF-SEG-05 en el filtro real: la consulta de saldo solo acepta la credencial del socio, y esa
 * credencial no abre ninguna ruta interna.
 */
@WebMvcTest(controllers = { ConsultaSaldoController.class, CredencialSocioController.class,
        UsuarioController.class, AutenticacionController.class })
@Import({ SecurityConfig.class, JwtConfig.class, RespuestasSeguridad.class, TokenService.class, UsuarioActual.class })
class CanalSocioSeguridadTest {

    private static final String CONSULTA = """
            {"cedula":"0100000074","numeroCuenta":"AHO-2026-000001"}""";

    @Autowired
    MockMvc mvc;
    @Autowired
    TokenService tokens;
    @MockitoBean
    ServicioWebConsulta consultas;
    @MockitoBean
    CredencialSocioService credenciales;
    @MockitoBean
    UsuarioService usuarioService;
    @MockitoBean
    AutenticacionService autenticacionService;

    @Test
    void sinCredencialLaConsultaResponde401() throws Exception {
        mvc.perform(consulta()).andExpect(status().isUnauthorized());
    }

    @Test
    void elSocioConsultaConSuCredencial() throws Exception {
        when(consultas.consultar(any())).thenReturn(new ConsultaSaldoResponse(new BigDecimal("70.00"), List.of()));
        mvc.perform(consulta().header("Authorization", "Bearer " + tokenSocio()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saldo").value(70.00));
    }

    @Test
    void unTokenInternoNoUsaElCanalDelSocio() throws Exception {
        mvc.perform(conToken(tokenInterno(PerfilesBase.CAJERO), consulta())).andExpect(status().isForbidden());
    }

    @Test
    void laCredencialDelSocioNoAbreRutasInternas() throws Exception {
        String socio = tokenSocio();
        mvc.perform(conToken(socio, get("/api/usuarios"))).andExpect(status().isForbidden());
        mvc.perform(conToken(socio, get("/api/auth/yo"))).andExpect(status().isForbidden());
        mvc.perform(conToken(socio, post("/api/auth/renovar"))).andExpect(status().isForbidden());
        mvc.perform(conToken(socio, post("/api/movimientos/ahorros/depositos"))).andExpect(status().isForbidden());
        mvc.perform(conToken(socio, post("/api/socios/1/credencial-consulta"))).andExpect(status().isForbidden());
    }

    @Test
    void sinTokenLasRutasInternasSiguenRespondiendo401() throws Exception {
        mvc.perform(get("/api/auth/yo")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/movimientos/ahorros/depositos")).andExpect(status().isUnauthorized());
    }

    @Test
    void ventanillaEmiteLaCredencialYElContadorNo() throws Exception {
        when(credenciales.emitir(1)).thenReturn(
                new CredencialSocioResponse(1, "0100000074", "t", Instant.now().plusSeconds(60)));
        mvc.perform(conToken(tokenInterno(PerfilesBase.CAJERO), post("/api/socios/1/credencial-consulta")))
                .andExpect(status().isCreated());
        mvc.perform(conToken(tokenInterno(PerfilesBase.CONTADOR), post("/api/socios/1/credencial-consulta")))
                .andExpect(status().isForbidden());
    }

    private static MockHttpServletRequestBuilder consulta() {
        return post(ConsultaSaldoController.RUTA).contentType(MediaType.APPLICATION_JSON).content(CONSULTA);
    }

    private static MockHttpServletRequestBuilder conToken(String token, MockHttpServletRequestBuilder peticion) {
        return peticion.header("Authorization", "Bearer " + token);
    }

    private String tokenSocio() {
        Socio socio = new Socio();
        socio.setIdSocio(1);
        socio.setCedula("0100000074");
        return tokens.emitirSocio(socio).valor();
    }

    private String tokenInterno(String nombrePerfil) {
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
        return tokens.emitir(u).valor();
    }
}
