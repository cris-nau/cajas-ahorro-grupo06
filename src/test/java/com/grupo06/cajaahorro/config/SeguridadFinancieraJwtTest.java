package com.grupo06.cajaahorro.config;

import static com.grupo06.cajaahorro.service.AccionFinanciera.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import com.grupo06.cajaahorro.model.EstadoSocio;
import com.grupo06.cajaahorro.model.Socio;
import com.grupo06.cajaahorro.repository.SocioRepository;
import com.grupo06.cajaahorro.service.AccionFinanciera;
import com.grupo06.cajaahorro.service.TokenService;
import com.grupo06.cajaahorro.service.SeguridadFinanciera.Identidad;
import com.grupo06.cajaahorro.service.UsuarioActual;

/** Traducción de la matriz de RF-002 a las acciones financieras, con los perfiles base. */
class SeguridadFinancieraJwtTest {

    private final SocioRepository socios = mock(SocioRepository.class);
    private final SeguridadFinancieraJwt seguridad = new SeguridadFinancieraJwt(new UsuarioActual(), socios);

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

    @Test
    void elSocioActivoSoloConsultaSuSaldo() {
        socio(EstadoSocio.ACTIVO, "0100000074");
        Identidad socio = credencialSocio(1, "0100000074").orElseThrow();
        assertThat(socio.idUsuario()).isNull();
        assertThat(socio.idSocio()).isEqualTo(1);
        assertThat(socio.cedula()).isEqualTo("0100000074");
        assertThat(socio.permisos()).containsExactly(CONSULTAR_SALDO);
    }

    @Test
    void unSocioInactivadoPierdeLaConsultaAunqueSuCredencialNoHayaVencido() {
        socio(EstadoSocio.INACTIVO, "0100000074");
        assertThat(credencialSocio(1, "0100000074")).isEmpty();
    }

    @Test
    void unaCredencialConOtraCedulaNoIdentificaAlSocio() {
        socio(EstadoSocio.ACTIVO, "0100000074");
        assertThat(credencialSocio(1, "0100000082")).isEmpty();
    }

    @Test
    void ningunPerfilInternoTieneLaConsultaDelSocio() {
        for (String perfil : List.of(PerfilesBase.ADMINISTRADOR, PerfilesBase.CAJERO, PerfilesBase.COMITE_CREDITO,
                PerfilesBase.CONTADOR, PerfilesBase.GERENCIA)) {
            assertThat(sesion(1, perfil).permisos()).doesNotContain(CONSULTAR_SALDO);
        }
    }

    private void socio(EstadoSocio estado, String cedula) {
        Socio s = new Socio();
        s.setIdSocio(1);
        s.setCedula(cedula);
        s.setEstado(estado);
        when(socios.findById(1)).thenReturn(Optional.of(s));
    }

    private Optional<Identidad> credencialSocio(int idSocio, String cedula) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "HS256").subject("socio:" + idSocio)
                .claim(TokenService.CLAIM_CANAL, TokenService.CANAL_SOCIO)
                .claim(TokenService.CLAIM_ID_SOCIO, idSocio).claim(TokenService.CLAIM_CEDULA, cedula)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt,
                List.of(new SimpleGrantedAuthority(TokenService.PERMISO_CONSULTA_SOCIO))));
        return seguridad.actual();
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
