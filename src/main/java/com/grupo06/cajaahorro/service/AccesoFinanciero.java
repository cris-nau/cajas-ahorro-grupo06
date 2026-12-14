package com.grupo06.cajaahorro.service;

import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.grupo06.cajaahorro.exception.AccesoFinancieroException;
import com.grupo06.cajaahorro.service.SeguridadFinanciera.Identidad;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AccesoFinanciero {

    private final Optional<SeguridadFinanciera> seguridad;

    public Integer exigir(AccionFinanciera accion) {
        Integer operador = autorizar(accion).idUsuario();
        if (operador == null || operador <= 0) {
            throw prohibido();
        }
        return operador;
    }

    public Integer exigirTitular(String cedula) {
        Identidad titular = autorizar(AccionFinanciera.CONSULTAR_SALDO);
        if (titular.idSocio() == null || titular.idSocio() <= 0 || cedula == null || !cedula.equals(titular.cedula())) {
            throw prohibido();
        }
        return titular.idSocio();
    }

    private Identidad autorizar(AccionFinanciera accion) {
        Identidad identidad = seguridad.flatMap(SeguridadFinanciera::actual)
                .orElseThrow(() -> new AccesoFinancieroException(HttpStatus.UNAUTHORIZED,
                        "Se requiere una credencial vigente"));
        if (!identidad.permisos().contains(accion)) {
            throw prohibido();
        }
        return identidad;
    }

    private AccesoFinancieroException prohibido() {
        return new AccesoFinancieroException(HttpStatus.FORBIDDEN, "Acceso denegado");
    }
}
