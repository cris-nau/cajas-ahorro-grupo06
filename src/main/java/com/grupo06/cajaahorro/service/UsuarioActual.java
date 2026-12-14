package com.grupo06.cajaahorro.service;

import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import com.grupo06.cajaahorro.exception.AutenticacionException;

/**
 * Identidad del usuario autenticado, leída del token JWT de la petición en curso.
 * Los demás módulos la usan para saber quién opera (id_usuario en movimientos, bitácora, etc.).
 */
@Component
public class UsuarioActual {

    public static final String CLAIM_ID_USUARIO = "idUsuario";
    public static final String CLAIM_PERFIL = "perfil";
    public static final String CLAIM_PERMISOS = "permisos";

    /** Id del usuario autenticado; lanza 401 si no hay sesión. */
    public Integer id() {
        Object id = jwt().getClaims().get(CLAIM_ID_USUARIO);
        if (id instanceof Number n) {
            return n.intValue();
        }
        throw sinSesion();
    }

    public String nombreUsuario() {
        return jwt().getSubject();
    }

    public String perfil() {
        return jwt().getClaimAsString(CLAIM_PERFIL);
    }

    /** Permisos MODULO:ACCION del token. */
    public Set<String> permisos() {
        return autenticacion().getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toUnmodifiableSet());
    }

    public boolean tienePermiso(String permiso) {
        return permisos().contains(permiso);
    }

    private Jwt jwt() {
        if (autenticacion().getPrincipal() instanceof Jwt jwt) {
            return jwt;
        }
        throw sinSesion();
    }

    private Authentication autenticacion() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw sinSesion();
        }
        return auth;
    }

    private AutenticacionException sinSesion() {
        return new AutenticacionException(HttpStatus.UNAUTHORIZED, "Debe iniciar sesión para realizar esta acción");
    }
}
