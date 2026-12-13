package com.grupo06.cajaahorro.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.grupo06.cajaahorro.model.EstadoSocio;
import com.grupo06.cajaahorro.model.Socio;

public record SocioResponse(
        Integer idSocio,
        String cedula,
        String nombres,
        String apellidos,
        LocalDate fechaNacimiento,
        String direccion,
        String telefono,
        String correo,
        Integer idRepresentante,
        EstadoSocio estado,
        LocalDateTime fechaRegistro
) {
    public static SocioResponse desde(Socio s) {
        return new SocioResponse(
                s.getIdSocio(), s.getCedula(), s.getNombres(), s.getApellidos(),
                s.getFechaNacimiento(), s.getDireccion(), s.getTelefono(), s.getCorreo(),
                s.getRepresentante() != null ? s.getRepresentante().getIdSocio() : null,
                s.getEstado(), s.getFechaRegistro());
    }
}
