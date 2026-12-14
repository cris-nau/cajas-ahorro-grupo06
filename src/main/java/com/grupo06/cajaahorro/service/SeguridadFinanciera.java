package com.grupo06.cajaahorro.service;

import java.util.Optional;
import java.util.Set;

/** Adaptador de RF-002. Solo acepta identidad y permisos ya verificados en la sesión o el canal. */
public interface SeguridadFinanciera {

    Optional<Identidad> actual();

    record Identidad(Integer idUsuario, Integer idSocio, String cedula, Set<AccionFinanciera> permisos) {
        public Identidad {
            permisos = Set.copyOf(permisos);
        }
    }
}
