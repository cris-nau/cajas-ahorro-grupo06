package com.grupo06.cajaahorro.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.grupo06.cajaahorro.model.Socio;
import com.grupo06.cajaahorro.model.Usuario;

/**
 * Emite los tokens JWT firmados (HS256): el de los usuarios internos, con su id, perfil y permisos, y la
 * credencial del canal del socio (RF-012, RNF-SEG-05), que solo permite consultar su propio saldo.
 */
@Service
public class TokenService {

    public static final String EMISOR = "cajaahorro-grupo06";
    /** Claims de la credencial del socio. */
    public static final String CLAIM_CANAL = "canal";
    public static final String CANAL_SOCIO = "SOCIO";
    public static final String CLAIM_ID_SOCIO = "idSocio";
    public static final String CLAIM_CEDULA = "cedula";
    /** Única autoridad de la credencial del socio: no coincide con ningún permiso MODULO:ACCION interno. */
    public static final String PERMISO_CONSULTA_SOCIO = "CANAL_SOCIO:CONSULTAR_SALDO";

    private final JwtEncoder encoder;
    private final long minutos;
    private final long diasSocio;

    public TokenService(JwtEncoder encoder, @Value("${app.jwt.minutos:10}") long minutos,
                        @Value("${app.jwt.socio-dias:30}") long diasSocio) {
        this.encoder = encoder;
        this.minutos = minutos;
        this.diasSocio = diasSocio;
    }

    public record TokenEmitido(String valor, Instant expiraEn) {}

    public TokenEmitido emitir(Usuario usuario) {
        Instant ahora = Instant.now();
        Instant expira = ahora.plus(minutos, ChronoUnit.MINUTES);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(EMISOR)
                .subject(usuario.getNombreUsuario())
                .issuedAt(ahora)
                .expiresAt(expira)
                .claim(UsuarioActual.CLAIM_ID_USUARIO, usuario.getIdUsuario())
                .claim(UsuarioActual.CLAIM_PERFIL, usuario.getPerfil().getNombre())
                .claim(UsuarioActual.CLAIM_PERMISOS, List.copyOf(usuario.getPerfil().listaPermisos()))
                .build();
        JwsHeader cabecera = JwsHeader.with(MacAlgorithm.HS256).build();
        String valor = encoder.encode(JwtEncoderParameters.from(cabecera, claims)).getTokenValue();
        return new TokenEmitido(valor, expira);
    }

    /** Credencial del canal web del socio: identifica al socio y solo permite consultar su saldo (RF-012). */
    public TokenEmitido emitirSocio(Socio socio) {
        Instant ahora = Instant.now();
        Instant expira = ahora.plus(diasSocio, ChronoUnit.DAYS);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(EMISOR)
                .subject("socio:" + socio.getIdSocio())
                .issuedAt(ahora)
                .expiresAt(expira)
                .claim(CLAIM_CANAL, CANAL_SOCIO)
                .claim(CLAIM_ID_SOCIO, socio.getIdSocio())
                .claim(CLAIM_CEDULA, socio.getCedula())
                .claim(UsuarioActual.CLAIM_PERMISOS, List.of(PERMISO_CONSULTA_SOCIO))
                .build();
        JwsHeader cabecera = JwsHeader.with(MacAlgorithm.HS256).build();
        String valor = encoder.encode(JwtEncoderParameters.from(cabecera, claims)).getTokenValue();
        return new TokenEmitido(valor, expira);
    }
}
