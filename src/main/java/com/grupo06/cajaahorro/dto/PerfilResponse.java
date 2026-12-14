package com.grupo06.cajaahorro.dto;

import java.util.Map;
import java.util.Set;

import com.grupo06.cajaahorro.model.Accion;
import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.Modulo;
import com.grupo06.cajaahorro.model.Perfil;

public record PerfilResponse(
        Integer idPerfil,
        String nombre,
        String descripcion,
        Map<Modulo, Set<Accion>> permisos,
        EstadoRegistro estado
) {
    public static PerfilResponse desde(Perfil p) {
        return new PerfilResponse(p.getIdPerfil(), p.getNombre(), p.getDescripcion(),
                p.matrizPermisos(), p.getEstado());
    }
}
