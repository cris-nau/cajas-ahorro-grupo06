package com.grupo06.cajaahorro.config;

import static com.grupo06.cajaahorro.model.Accion.APROBAR;
import static com.grupo06.cajaahorro.model.Accion.CONSULTAR;
import static com.grupo06.cajaahorro.model.Accion.EXPORTAR;
import static com.grupo06.cajaahorro.model.Accion.REGISTRAR;
import static com.grupo06.cajaahorro.model.Accion.REVERSAR;
import static com.grupo06.cajaahorro.model.Modulo.CONTABILIDAD;
import static com.grupo06.cajaahorro.model.Modulo.MOVIMIENTOS;
import static com.grupo06.cajaahorro.model.Modulo.REPORTES;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import com.grupo06.cajaahorro.model.EstadoSocio;
import com.grupo06.cajaahorro.repository.SocioRepository;
import com.grupo06.cajaahorro.service.AccionFinanciera;
import com.grupo06.cajaahorro.service.SeguridadFinanciera;
import com.grupo06.cajaahorro.service.TokenService;
import com.grupo06.cajaahorro.service.UsuarioActual;

/**
 * Conecta el módulo financiero con RF-002: la identidad y los permisos salen del JWT de la sesión.
 * Cada acción financiera exige todos los permisos de la matriz que tenga asignados.
 * La credencial del socio (RF-012) solo concede CONSULTAR_SALDO, y solo mientras el socio siga activo.
 */
@Component
public class SeguridadFinancieraJwt implements SeguridadFinanciera {

    static final Map<AccionFinanciera, Set<String>> PERMISOS_REQUERIDOS = new EnumMap<>(Map.ofEntries(
            // RF-008 a RF-011: ventanilla
            Map.entry(AccionFinanciera.DEPOSITAR_AHORRO, Set.of(MOVIMIENTOS.permiso(REGISTRAR))),
            Map.entry(AccionFinanciera.RETIRAR_AHORRO, Set.of(MOVIMIENTOS.permiso(REGISTRAR))),
            Map.entry(AccionFinanciera.DEPOSITAR_APORTACION, Set.of(MOVIMIENTOS.permiso(REGISTRAR))),
            Map.entry(AccionFinanciera.RETIRAR_APORTACION, Set.of(MOVIMIENTOS.permiso(REGISTRAR))),
            Map.entry(AccionFinanciera.EXPORTAR_COMPROBANTE, Set.of(MOVIMIENTOS.permiso(EXPORTAR))),
            // RF-018 y RF-019: asientos y cierre
            Map.entry(AccionFinanciera.REGISTRAR_ASIENTO, Set.of(CONTABILIDAD.permiso(REGISTRAR))),
            Map.entry(AccionFinanciera.REVERSAR_ASIENTO, Set.of(CONTABILIDAD.permiso(REVERSAR))),
            Map.entry(AccionFinanciera.CERRAR_DIA, Set.of(CONTABILIDAD.permiso(APROBAR))),
            // RF-020: Libro Diario para Contador, Auditor y Gerencia (no Cajero ni Comité)
            Map.entry(AccionFinanciera.CONSULTAR_DIARIO, Set.of(CONTABILIDAD.permiso(CONSULTAR))),
            Map.entry(AccionFinanciera.EXPORTAR_DIARIO,
                    Set.of(CONTABILIDAD.permiso(CONSULTAR), REPORTES.permiso(EXPORTAR)))));
    // CONSULTAR_SALDO no se asigna a ningún perfil interno: es del canal web del socio (RF-012).

    private final UsuarioActual usuarioActual;
    private final SocioRepository socios;

    public SeguridadFinancieraJwt(UsuarioActual usuarioActual, SocioRepository socios) {
        this.usuarioActual = usuarioActual;
        this.socios = socios;
    }

    @Override
    public Optional<Identidad> actual() {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token)) {
            return Optional.empty();
        }
        if (TokenService.CANAL_SOCIO.equals(token.getToken().getClaimAsString(TokenService.CLAIM_CANAL))) {
            return socio(token.getToken());
        }
        Set<String> permisos = usuarioActual.permisos();
        Set<AccionFinanciera> acciones = PERMISOS_REQUERIDOS.entrySet().stream()
                .filter(e -> permisos.containsAll(e.getValue()))
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
        return Optional.of(new Identidad(usuarioActual.id(), null, null, acciones));
    }

    /** Un socio inactivado deja de consultar aunque su credencial no haya vencido. */
    private Optional<Identidad> socio(Jwt jwt) {
        Object id = jwt.getClaims().get(TokenService.CLAIM_ID_SOCIO);
        String cedula = jwt.getClaimAsString(TokenService.CLAIM_CEDULA);
        if (!(id instanceof Number numero) || cedula == null) {
            return Optional.empty();
        }
        return socios.findById(numero.intValue())
                .filter(s -> s.getEstado() == EstadoSocio.ACTIVO && cedula.equals(s.getCedula()))
                .map(s -> new Identidad(null, s.getIdSocio(), s.getCedula(), Set.of(AccionFinanciera.CONSULTAR_SALDO)));
    }
}
