package com.grupo06.cajaahorro.controller;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.grupo06.cajaahorro.dto.CambioClaveRequest;
import com.grupo06.cajaahorro.dto.LoginRequest;
import com.grupo06.cajaahorro.dto.LoginResponse;
import com.grupo06.cajaahorro.dto.validacion.PoliticaClave;
import com.grupo06.cajaahorro.exception.AutenticacionException;
import com.grupo06.cajaahorro.exception.ManejadorGlobalErrores;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.service.AutenticacionService;
import com.grupo06.cajaahorro.service.UsuarioActual;

/** RNF-SEG-01 y RNF-SEG-06: login, bloqueo, renovación, sesión actual y cambio de clave. */
class AutenticacionControllerTest {

    private static final String JSON_LOGIN = "{\"nombreUsuario\":\"cajero\",\"clave\":\"Demo2026\"}";
    private static final LoginRequest LOGIN = new LoginRequest("cajero", "Demo2026");
    private static final String JSON_CAMBIO = "{\"claveActual\":\"Demo2026\",\"claveNueva\":\"Nueva2026x\"}";
    private static final CambioClaveRequest CAMBIO = new CambioClaveRequest("Demo2026", "Nueva2026x");

    private final AutenticacionService servicio = mock(AutenticacionService.class);
    private final UsuarioActual usuarioActual = mock(UsuarioActual.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new AutenticacionController(servicio, usuarioActual))
            .setControllerAdvice(new ManejadorGlobalErrores()).build();

    private static LoginResponse sesion(String token) {
        return new LoginResponse(token, "Bearer", Instant.parse("2026-12-28T15:10:00Z"), 7, "cajero", "CAJERO",
                Set.of("SOCIOS:CONSULTAR"));
    }

    private static AutenticacionException error(HttpStatus estado, String mensaje) {
        return new AutenticacionException(estado, mensaje);
    }

    @Test
    void iniciaSesionYDevuelveElTokenConSusPermisos() throws Exception {
        when(servicio.login(LOGIN)).thenReturn(sesion("token-1"));

        mvc.perform(post("/api/auth/login").contentType(APPLICATION_JSON).content(JSON_LOGIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("token-1"))
                .andExpect(jsonPath("$.tipo").value("Bearer"))
                .andExpect(jsonPath("$.expiraEn").value("2026-12-28T15:10:00Z"))
                .andExpect(jsonPath("$.perfil").value("CAJERO"))
                .andExpect(jsonPath("$.permisos[0]").value("SOCIOS:CONSULTAR"));
    }

    @Test
    void elLoginExigeUsuarioYClaveSinLlamarAlServicio() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(APPLICATION_JSON).content("{\"nombreUsuario\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.nombreUsuario").value("El nombre de usuario es obligatorio"))
                .andExpect(jsonPath("$.campos.clave").value("La clave es obligatoria"));
        verifyNoInteractions(servicio);
    }

    @Test
    void credencialesIncorrectasResponden401() throws Exception {
        when(servicio.login(LOGIN)).thenThrow(error(HttpStatus.UNAUTHORIZED, "Usuario o clave incorrectos"));

        mvc.perform(post("/api/auth/login").contentType(APPLICATION_JSON).content(JSON_LOGIN))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.estado").value(401))
                .andExpect(jsonPath("$.error").value("Usuario o clave incorrectos"));
    }

    @Test
    void unUsuarioBloqueadoPorIntentosResponde423() throws Exception {
        String mensaje = "Usuario bloqueado por 5 intentos fallidos. Intente nuevamente después de las 10:15";
        when(servicio.login(LOGIN)).thenThrow(error(HttpStatus.LOCKED, mensaje));

        mvc.perform(post("/api/auth/login").contentType(APPLICATION_JSON).content(JSON_LOGIN))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.estado").value(423))
                .andExpect(jsonPath("$.error").value(mensaje));
    }

    @Test
    void unUsuarioInactivoResponde403() throws Exception {
        when(servicio.login(LOGIN)).thenThrow(error(HttpStatus.FORBIDDEN, "El usuario está inactivo. Contacte al administrador"));

        mvc.perform(post("/api/auth/login").contentType(APPLICATION_JSON).content(JSON_LOGIN))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("El usuario está inactivo. Contacte al administrador"));
    }

    @Test
    void renuevaElToken() throws Exception {
        when(servicio.renovar()).thenReturn(sesion("token-2"));

        mvc.perform(post("/api/auth/renovar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("token-2"));
    }

    @Test
    void renovarUnaSesionInvalidaResponde401() throws Exception {
        when(servicio.renovar()).thenThrow(error(HttpStatus.UNAUTHORIZED, "La sesión ya no es válida"));

        mvc.perform(post("/api/auth/renovar"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("La sesión ya no es válida"));
    }

    @Test
    void muestraElUsuarioDeLaSesion() throws Exception {
        when(usuarioActual.id()).thenReturn(7);
        when(usuarioActual.nombreUsuario()).thenReturn("cajero");
        when(usuarioActual.perfil()).thenReturn("CAJERO");
        when(usuarioActual.permisos()).thenReturn(Set.of("SOCIOS:CONSULTAR", "MOVIMIENTOS:REGISTRAR"));

        mvc.perform(get("/api/auth/yo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idUsuario").value(7))
                .andExpect(jsonPath("$.nombreUsuario").value("cajero"))
                .andExpect(jsonPath("$.perfil").value("CAJERO"))
                .andExpect(jsonPath("$.permisos", containsInAnyOrder("SOCIOS:CONSULTAR", "MOVIMIENTOS:REGISTRAR")));
        verifyNoInteractions(servicio);
    }

    @Test
    void sinSesionLaConsultaDelUsuarioResponde401() throws Exception {
        when(usuarioActual.id()).thenThrow(error(HttpStatus.UNAUTHORIZED, "Debe iniciar sesión para realizar esta acción"));

        mvc.perform(get("/api/auth/yo"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Debe iniciar sesión para realizar esta acción"));
    }

    @Test
    void cambiaLaClaveYResponde204SinCuerpo() throws Exception {
        mvc.perform(post("/api/auth/cambiar-clave").contentType(APPLICATION_JSON).content(JSON_CAMBIO))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        verify(servicio).cambiarClave(CAMBIO);
    }

    @Test
    void laClaveNuevaDebeCumplirLaPolitica() throws Exception {
        mvc.perform(post("/api/auth/cambiar-clave").contentType(APPLICATION_JSON)
                        .content("{\"claveActual\":\"\",\"claveNueva\":\"sin numeros\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.claveActual").value("La clave actual es obligatoria"))
                .andExpect(jsonPath("$.campos.claveNueva").value(PoliticaClave.MENSAJE));
        verifyNoInteractions(servicio);
    }

    @Test
    void unaClaveActualIncorrectaResponde409() throws Exception {
        doThrow(new ReglaNegocioException("La clave actual no es correcta", "claveActual"))
                .when(servicio).cambiarClave(CAMBIO);

        mvc.perform(post("/api/auth/cambiar-clave").contentType(APPLICATION_JSON).content(JSON_CAMBIO))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.claveActual").value("La clave actual no es correcta"));
    }
}
