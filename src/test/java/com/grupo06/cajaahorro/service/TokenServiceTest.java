package com.grupo06.cajaahorro.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.Perfil;
import com.grupo06.cajaahorro.model.Socio;
import com.grupo06.cajaahorro.model.Usuario;
import com.grupo06.cajaahorro.service.TokenService.TokenEmitido;
import com.nimbusds.jose.jwk.source.ImmutableSecret;

/**
 * Firma y lee los tokens con Nimbus real (la misma configuración que JwtConfig), para comprobar los claims
 * que reciben SecurityConfig y UsuarioActual. Un mock del encoder solo comprobaría que se llamó.
 */
class TokenServiceTest {

    private static final SecretKey CLAVE = clave("clave-de-pruebas-de-al-menos-32-bytes!");

    private static SecretKey clave(String texto) {
        return new SecretKeySpec(texto.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    private static TokenService servicio(long minutos, long diasSocio) {
        return new TokenService(new NimbusJwtEncoder(new ImmutableSecret<>(CLAVE)), minutos, diasSocio);
    }

    private static Jwt leer(String token, SecretKey clave) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(clave).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(TokenService.EMISOR));
        return decoder.decode(token);
    }

    private static Usuario cajero() {
        Perfil perfil = new Perfil();
        perfil.setIdPerfil(2);
        perfil.setNombre("CAJERO");
        perfil.setEstado(EstadoRegistro.ACTIVO);
        perfil.setPermisos("SOCIOS:REGISTRAR,MOVIMIENTOS:REGISTRAR,SOCIOS:CONSULTAR");
        Usuario u = new Usuario();
        u.setIdUsuario(7);
        u.setNombreUsuario("cajero");
        u.setPerfil(perfil);
        return u;
    }

    private static Socio socio() {
        Socio s = new Socio();
        s.setIdSocio(42);
        s.setCedula("1710034065");
        return s;
    }

    @Test
    void elTokenInternoLlevaLaIdentidadYLosPermisosDelPerfil() {
        TokenEmitido emitido = servicio(10, 30).emitir(cajero());

        Jwt jwt = leer(emitido.valor(), CLAVE);
        assertThat(jwt.getHeaders()).containsEntry("alg", "HS256");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo(TokenService.EMISOR);
        assertThat(jwt.getSubject()).isEqualTo("cajero");
        assertThat(((Number) jwt.getClaim(UsuarioActual.CLAIM_ID_USUARIO)).intValue()).isEqualTo(7);
        assertThat(jwt.getClaimAsString(UsuarioActual.CLAIM_PERFIL)).isEqualTo("CAJERO");
        assertThat(jwt.getClaimAsStringList(UsuarioActual.CLAIM_PERMISOS))
                .containsExactly("MOVIMIENTOS:REGISTRAR", "SOCIOS:CONSULTAR", "SOCIOS:REGISTRAR");
        assertThat(jwt.hasClaim(TokenService.CLAIM_CANAL)).isFalse();
    }

    @Test
    void elTokenInternoVenceALosDiezMinutos() {
        Instant antes = Instant.now().truncatedTo(ChronoUnit.SECONDS);

        TokenEmitido emitido = servicio(10, 30).emitir(cajero());

        Jwt jwt = leer(emitido.valor(), CLAVE);
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(10));
        assertThat(jwt.getIssuedAt()).isBetween(antes, Instant.now());
        // La expiración que devuelve el login es la misma que lleva el token (el JWT guarda segundos).
        assertThat(emitido.expiraEn().truncatedTo(ChronoUnit.SECONDS)).isEqualTo(jwt.getExpiresAt());
    }

    @Test
    void respetaLaVigenciaConfigurada() {
        Jwt jwt = leer(servicio(1, 30).emitir(cajero()).valor(), CLAVE);

        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(1));
    }

    @Test
    void laCredencialDelSocioSoloPermiteConsultarSuSaldo() {
        TokenEmitido emitido = servicio(10, 30).emitirSocio(socio());

        Jwt jwt = leer(emitido.valor(), CLAVE);
        assertThat(jwt.getSubject()).isEqualTo("socio:42");
        assertThat(jwt.getClaimAsString(TokenService.CLAIM_CANAL)).isEqualTo(TokenService.CANAL_SOCIO);
        assertThat(((Number) jwt.getClaim(TokenService.CLAIM_ID_SOCIO)).intValue()).isEqualTo(42);
        assertThat(jwt.getClaimAsString(TokenService.CLAIM_CEDULA)).isEqualTo("1710034065");
        assertThat(jwt.getClaimAsStringList(UsuarioActual.CLAIM_PERMISOS))
                .containsExactly(TokenService.PERMISO_CONSULTA_SOCIO);
        // Sin idUsuario ni perfil, UsuarioActual no la acepta como sesión del personal.
        assertThat(jwt.hasClaim(UsuarioActual.CLAIM_ID_USUARIO)).isFalse();
        assertThat(jwt.hasClaim(UsuarioActual.CLAIM_PERFIL)).isFalse();
    }

    @Test
    void laCredencialDelSocioVenceEnLosDiasConfigurados() {
        TokenEmitido emitido = servicio(10, 30).emitirSocio(socio());

        Jwt jwt = leer(emitido.valor(), CLAVE);
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofDays(30));
        assertThat(emitido.expiraEn().truncatedTo(ChronoUnit.SECONDS)).isEqualTo(jwt.getExpiresAt());
        Jwt corta = leer(servicio(10, 2).emitirSocio(socio()).valor(), CLAVE);
        assertThat(Duration.between(corta.getIssuedAt(), corta.getExpiresAt())).isEqualTo(Duration.ofDays(2));
    }
}
