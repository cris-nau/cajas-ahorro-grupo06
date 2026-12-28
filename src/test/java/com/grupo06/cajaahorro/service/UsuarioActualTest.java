package com.grupo06.cajaahorro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import com.grupo06.cajaahorro.exception.AutenticacionException;

/** Identidad del usuario de la petición, leída del JWT que dejó el filtro de seguridad en el contexto. */
class UsuarioActualTest {

    private static final String SIN_SESION = "Debe iniciar sesión para realizar esta acción";
    private static final List<SimpleGrantedAuthority> PERMISOS_CAJERO =
            List.of(new SimpleGrantedAuthority("SOCIOS:CONSULTAR"), new SimpleGrantedAuthority("MOVIMIENTOS:REGISTRAR"));

    private final UsuarioActual usuarioActual = new UsuarioActual();

    @AfterEach
    void limpiarContexto() {
        SecurityContextHolder.clearContext();
    }

    private static void autenticar(Authentication autenticacion) {
        SecurityContextHolder.getContext().setAuthentication(autenticacion);
    }

    private static Jwt.Builder jwt() {
        return Jwt.withTokenValue("token").header("alg", "HS256").subject("cajero");
    }

    private static void sesionDelCajero(Object idUsuario) {
        autenticar(new JwtAuthenticationToken(
                jwt().claim(UsuarioActual.CLAIM_ID_USUARIO, idUsuario).claim(UsuarioActual.CLAIM_PERFIL, "CAJERO").build(),
                PERMISOS_CAJERO));
    }

    private static void esperarSinSesion(org.assertj.core.api.ThrowableAssert.ThrowingCallable llamada) {
        assertThatThrownBy(llamada)
                .isInstanceOf(AutenticacionException.class)
                .hasMessage(SIN_SESION)
                .extracting("estado").isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void leeLaIdentidadDelTokenInterno() {
        sesionDelCajero(7L);

        assertThat(usuarioActual.id()).isEqualTo(7);
        assertThat(usuarioActual.nombreUsuario()).isEqualTo("cajero");
        assertThat(usuarioActual.perfil()).isEqualTo("CAJERO");
    }

    @Test
    void devuelveExactamenteLosPermisosDelToken() {
        sesionDelCajero(7);

        assertThat(usuarioActual.permisos()).containsExactlyInAnyOrder("SOCIOS:CONSULTAR", "MOVIMIENTOS:REGISTRAR");
        assertThat(usuarioActual.tienePermiso("SOCIOS:CONSULTAR")).isTrue();
        assertThat(usuarioActual.tienePermiso("CONFIGURACION:EDITAR")).isFalse();
    }

    @Test
    void losPermisosNoSePuedenModificar() {
        sesionDelCajero(7);
        Set<String> permisos = usuarioActual.permisos();

        assertThatThrownBy(() -> permisos.add("CONFIGURACION:EDITAR")).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void sinAutenticacionResponde401() {
        esperarSinSesion(usuarioActual::id);
        esperarSinSesion(usuarioActual::permisos);
    }

    @Test
    void unaAutenticacionNoConfirmadaResponde401() {
        // El constructor de dos argumentos crea una autenticación con isAuthenticated() = false.
        autenticar(new UsernamePasswordAuthenticationToken("cajero", "clave"));

        esperarSinSesion(usuarioActual::id);
        esperarSinSesion(usuarioActual::permisos);
    }

    @Test
    void elUsuarioAnonimoNoTieneSesionAunqueSpringLoConsidereAutenticado() {
        autenticar(new AnonymousAuthenticationToken("clave", "anonymousUser",
                List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))));

        esperarSinSesion(usuarioActual::id);
        esperarSinSesion(usuarioActual::nombreUsuario);
        esperarSinSesion(usuarioActual::perfil);
    }

    @Test
    void laCredencialDelSocioNoSirveComoSesionDelPersonal() {
        autenticar(new JwtAuthenticationToken(
                jwt().subject("socio:42").claim(TokenService.CLAIM_CANAL, TokenService.CANAL_SOCIO)
                        .claim(TokenService.CLAIM_ID_SOCIO, 42).claim(TokenService.CLAIM_CEDULA, "1710034065").build(),
                List.of(new SimpleGrantedAuthority(TokenService.PERMISO_CONSULTA_SOCIO))));

        esperarSinSesion(usuarioActual::id);
        assertThat(usuarioActual.tienePermiso("SOCIOS:CONSULTAR")).isFalse();
    }

    @Test
    void unIdQueNoEsNumericoSeRechaza() {
        sesionDelCajero("7");

        esperarSinSesion(usuarioActual::id);
    }
}
