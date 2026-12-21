package com.grupo06.cajaahorro.config;

import static com.grupo06.cajaahorro.service.AccionFinanciera.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import com.grupo06.cajaahorro.service.AccionFinanciera;
import com.grupo06.cajaahorro.service.SeguridadFinanciera.Identidad;
import com.grupo06.cajaahorro.service.UsuarioActual;

/** Traducción de la matriz de RF-002 a las acciones financieras, con los perfiles base. */
class SeguridadFinancieraJwtTest {

    private final SeguridadFinancieraJwt seguridad = new SeguridadFinancieraJwt(new UsuarioActual());

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void cadaAccionFinancieraSalvoLaDelSocioTienePermisoAsignado() {
        assertThat(SeguridadFinancieraJwt.PERMISOS_REQUERIDOS.keySet())
                .containsExactlyInAnyOrderElementsOf(EnumSet.complementOf(EnumSet.of(CONSULTAR_SALDO)));
    }

    @Test
    void sinSesionJwtNoHayIdentidad() {
        assertThat(seguridad.actual()).isEmpty();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("x", null, List.of()));
        assertThat(seguridad.actual()).isEmpty();
    }

    @Test
    void cajeroOperaVentanillaPeroNoContabilidadNiLibroDiario() {
        Identidad cajero = sesion(7, PerfilesBase.CAJERO);
        assertThat(cajero.idUsuario()).isEqualTo(7);
        assertThat(cajero.permisos()).containsExactlyInAnyOrder(DEPOSITAR_AHORRO, RETIRAR_AHORRO,
                DEPOSITAR_APORTACION, RETIRAR_APORTACION, EXPORTAR_COMPROBANTE);
    }

    @Test
    void contadorLlevaLaContabilidadYElLibroDiarioPeroNoLaVentanilla() {
        assertThat(sesion(4, PerfilesBase.CONTADOR).permisos()).containsExactlyInAnyOrder(EXPORTAR_COMPROBANTE,
                REGISTRAR_ASIENTO, REVERSAR_ASIENTO, CERRAR_DIA, CONSULTAR_DIARIO, EXPORTAR_DIARIO);
    }

    @Test
    void gerenciaConsultaYExportaElLibroDiarioSinOperar() {
        assertThat(sesion(5, PerfilesBase.GERENCIA).permisos())
                .containsExactlyInAnyOrder(CONSULTAR_DIARIO, EXPORTAR_DIARIO);
    }

    @Test
    void comiteNoVeElLibroDiarioAunqueExporteReportes() {
        assertThat(sesion(3, PerfilesBase.COMITE_CREDITO).permisos()).isEmpty();
    }

    @Test
    void exportarElDiarioExigeTambienPoderConsultarlo() {
        Set<AccionFinanciera> soloExportar = conPermisos(9, "REPORTES:EXPORTAR").permisos();
        assertThat(soloExportar).doesNotContain(EXPORTAR_DIARIO);
    }

    private Identidad sesion(int id, String perfil) {
        String[] permisos = PerfilesBase.TODOS.stream().filter(d -> d.nombre().equals(perfil)).findFirst()
                .orElseThrow().permisos().entrySet().stream()
                .flatMap(e -> e.getValue().stream().map(a -> e.getKey().permiso(a)))
                .toArray(String[]::new);
        return conPermisos(id, permisos);
    }

    private Identidad conPermisos(int id, String... permisos) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "HS256").subject("u")
                .claim(UsuarioActual.CLAIM_ID_USUARIO, id).issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60)).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt,
                Arrays.stream(permisos).map(SimpleGrantedAuthority::new).toList()));
        return seguridad.actual().orElseThrow();
    }
}
