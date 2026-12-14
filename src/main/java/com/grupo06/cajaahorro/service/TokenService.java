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

import com.grupo06.cajaahorro.model.Usuario;

/** Emite el token JWT firmado (HS256) con el id, el perfil y los permisos del usuario. */
@Service
public class TokenService {

    public static final String EMISOR = "cajaahorro-grupo06";

    private final JwtEncoder encoder;
    private final long minutos;

    public TokenService(JwtEncoder encoder, @Value("${app.jwt.minutos:10}") long minutos) {
        this.encoder = encoder;
        this.minutos = minutos;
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
}
