package com.grupo06.cajaahorro.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.grupo06.cajaahorro.dto.CambioEstadoSocioRequest;
import com.grupo06.cajaahorro.dto.SocioRequest;
import com.grupo06.cajaahorro.dto.SocioResponse;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.EstadoSocio;
import com.grupo06.cajaahorro.model.Socio;
import com.grupo06.cajaahorro.repository.SocioRepository;

/** Reglas de negocio del socio (RF-005). */
@Service
public class SocioService {

    /** Supuesto operativo pendiente de validación estatutaria (Anexo C de la SRS). */
    private static final int EDAD_MINIMA = 18;

    private final SocioRepository socioRepository;

    public SocioService(SocioRepository socioRepository) {
        this.socioRepository = socioRepository;
    }

    @Transactional
    public SocioResponse crear(SocioRequest req) {
        if (socioRepository.existsByCedula(req.cedula())) {
            throw new ReglaNegocioException("Ya existe un socio registrado con esa cédula", "cedula");
        }
        Socio socio = new Socio();
        copiarDatos(req, socio);
        socio.setEstado(EstadoSocio.ACTIVO);
        socio.setFechaRegistro(LocalDateTime.now());
        return SocioResponse.desde(socioRepository.save(socio));
    }

    @Transactional(readOnly = true)
    public List<SocioResponse> listar(String apellidos) {
        List<Socio> socios = (apellidos == null || apellidos.isBlank())
                ? socioRepository.findAll()
                : socioRepository.findByApellidosContainingIgnoreCaseOrderByApellidosAsc(apellidos.trim());
        return socios.stream().map(SocioResponse::desde).toList();
    }

    @Transactional(readOnly = true)
    public SocioResponse buscarPorId(Integer id) {
        return SocioResponse.desde(obtener(id));
    }

    @Transactional(readOnly = true)
    public SocioResponse buscarPorCedula(String cedula) {
        return socioRepository.findByCedula(cedula)
                .map(SocioResponse::desde)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe un socio con la cédula " + cedula));
    }

    @Transactional
    public SocioResponse actualizar(Integer id, SocioRequest req) {
        Socio socio = obtener(id);
        if (!socio.getCedula().equals(req.cedula()) && socioRepository.existsByCedula(req.cedula())) {
            throw new ReglaNegocioException("Ya existe un socio registrado con esa cédula", "cedula");
        }
        copiarDatos(req, socio);
        return SocioResponse.desde(socio);
    }

    /** No se borran socios: solo se activan o inactivan para conservar el historial. */
    @Transactional
    public SocioResponse cambiarEstado(Integer id, CambioEstadoSocioRequest req) {
        Socio socio = obtener(id);
        socio.setEstado(req.estado());
        return SocioResponse.desde(socio);
    }

    /** Usado también por CuentaService. */
    @Transactional(readOnly = true)
    public Socio obtener(Integer id) {
        return socioRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe un socio con id " + id));
    }

    private void copiarDatos(SocioRequest req, Socio socio) {
        socio.setCedula(req.cedula());
        socio.setNombres(req.nombres().trim());
        socio.setApellidos(req.apellidos().trim());
        socio.setFechaNacimiento(req.fechaNacimiento());
        socio.setDireccion(req.direccion().trim());
        socio.setTelefono(req.telefono());
        socio.setCorreo(req.correo().trim().toLowerCase());
        socio.setRepresentante(validarEdadYRepresentante(req, socio.getIdSocio()));
    }

    /** Mayor de edad, o menor con un representante legal válido (RF-005). */
    private Socio validarEdadYRepresentante(SocioRequest req, Integer idSocioActual) {
        boolean esMenor = Period.between(req.fechaNacimiento(), LocalDate.now()).getYears() < EDAD_MINIMA;

        if (req.idRepresentante() == null) {
            if (esMenor) {
                throw new ReglaNegocioException(
                        "El socio es menor de " + EDAD_MINIMA + " años: debe indicar un representante legal",
                        "idRepresentante");
            }
            return null;
        }
        if (!esMenor) {
            throw new ReglaNegocioException("Solo los socios menores de edad llevan representante", "idRepresentante");
        }
        if (req.idRepresentante().equals(idSocioActual)) {
            throw new ReglaNegocioException("Un socio no puede ser su propio representante", "idRepresentante");
        }
        Socio representante = obtener(req.idRepresentante());
        if (representante.getEstado() != EstadoSocio.ACTIVO
                || Period.between(representante.getFechaNacimiento(), LocalDate.now()).getYears() < EDAD_MINIMA) {
            throw new ReglaNegocioException("El representante debe ser un socio activo y mayor de edad",
                    "idRepresentante");
        }
        return representante;
    }
}
