package com.grupo06.cajaahorro.dto;

import java.time.LocalDateTime;

import com.grupo06.cajaahorro.model.EstadoUsuario;
import com.grupo06.cajaahorro.model.Usuario;

/** Nunca incluye la clave ni su hash. */
public record UsuarioResponse(
        Integer idUsuario,
        String nombres,
        String cedula,
        String nombreUsuario,
        String correo,
        Integer idPerfil,
        String perfil,
        EstadoUsuario estado,
        int intentosFallidos,
        LocalDateTime bloqueadoHasta,
        LocalDateTime fechaCreacion
) {
    public static UsuarioResponse desde(Usuario u) {
        return new UsuarioResponse(
                u.getIdUsuario(), u.getNombres(), u.getCedula(), u.getNombreUsuario(), u.getCorreo(),
                u.getPerfil().getIdPerfil(), u.getPerfil().getNombre(), u.getEstado(),
                u.getIntentosFallidos(), u.getBloqueadoHasta(), u.getFechaCreacion());
    }
}
