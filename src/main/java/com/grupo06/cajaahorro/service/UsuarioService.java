package com.grupo06.cajaahorro.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.grupo06.cajaahorro.dto.CambioEstadoUsuarioRequest;
import com.grupo06.cajaahorro.dto.RestablecerClaveRequest;
import com.grupo06.cajaahorro.dto.UsuarioCrearRequest;
import com.grupo06.cajaahorro.dto.UsuarioEditarRequest;
import com.grupo06.cajaahorro.dto.UsuarioResponse;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.EstadoUsuario;
import com.grupo06.cajaahorro.model.Perfil;
import com.grupo06.cajaahorro.model.Usuario;
import com.grupo06.cajaahorro.repository.UsuarioRepository;

/** Gestión de usuarios internos (RF-001). Los usuarios no se borran: se desactivan o bloquean. */
@Service
public class UsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final PerfilService perfilService;
    private final PasswordEncoder passwordEncoder;
    private final BitacoraService bitacora;
    private final UsuarioActual usuarioActual;

    public UsuarioService(UsuarioRepository usuarioRepository, PerfilService perfilService,
                          PasswordEncoder passwordEncoder, BitacoraService bitacora, UsuarioActual usuarioActual) {
        this.usuarioRepository = usuarioRepository;
        this.perfilService = perfilService;
        this.passwordEncoder = passwordEncoder;
        this.bitacora = bitacora;
        this.usuarioActual = usuarioActual;
    }

    @Transactional
    public UsuarioResponse crear(UsuarioCrearRequest req) {
        String nombreUsuario = req.nombreUsuario().trim().toLowerCase();
        String correo = req.correo().trim().toLowerCase();
        validarUnicos(null, nombreUsuario, correo, req.cedula());

        Usuario usuario = new Usuario();
        usuario.setNombres(req.nombres().trim());
        usuario.setCedula(req.cedula());
        usuario.setNombreUsuario(nombreUsuario);
        usuario.setCorreo(correo);
        usuario.setPerfil(perfilActivo(req.idPerfil()));
        usuario.setClaveHash(passwordEncoder.encode(req.claveTemporal()));
        usuario.setEstado(EstadoUsuario.ACTIVO);
        usuario.setIntentosFallidos((short) 0);
        usuario.setFechaCreacion(LocalDateTime.now());

        UsuarioResponse creado = UsuarioResponse.desde(usuarioRepository.save(usuario));
        bitacora.registrar("CONFIGURACION", "CREAR_USUARIO", "Usuario", creado.idUsuario(), null, creado);
        return creado;
    }

    @Transactional(readOnly = true)
    public List<UsuarioResponse> listar() {
        return usuarioRepository.findAllByOrderByNombreUsuarioAsc().stream().map(UsuarioResponse::desde).toList();
    }

    @Transactional(readOnly = true)
    public UsuarioResponse buscarPorId(Integer id) {
        return UsuarioResponse.desde(obtener(id));
    }

    @Transactional
    public UsuarioResponse actualizar(Integer id, UsuarioEditarRequest req) {
        Usuario usuario = obtener(id);
        String nombreUsuario = req.nombreUsuario().trim().toLowerCase();
        String correo = req.correo().trim().toLowerCase();
        validarUnicos(usuario, nombreUsuario, correo, req.cedula());
        if (esUsuarioActual(id) && !usuario.getPerfil().getIdPerfil().equals(req.idPerfil())) {
            throw new ReglaNegocioException("No puede cambiar su propio perfil", "idPerfil");
        }

        UsuarioResponse previo = UsuarioResponse.desde(usuario);
        usuario.setNombres(req.nombres().trim());
        usuario.setCedula(req.cedula());
        usuario.setNombreUsuario(nombreUsuario);
        usuario.setCorreo(correo);
        if (!usuario.getPerfil().getIdPerfil().equals(req.idPerfil())) {
            usuario.setPerfil(perfilActivo(req.idPerfil()));
        }
        UsuarioResponse nuevo = UsuarioResponse.desde(usuario);
        bitacora.registrar("CONFIGURACION", "EDITAR_USUARIO", "Usuario", id, previo, nuevo);
        return nuevo;
    }

    /** Activar, desactivar o bloquear manualmente. Nadie puede cambiar su propio estado. */
    @Transactional
    public UsuarioResponse cambiarEstado(Integer id, CambioEstadoUsuarioRequest req) {
        if (esUsuarioActual(id)) {
            throw new ReglaNegocioException("No puede cambiar el estado de su propio usuario", "estado");
        }
        Usuario usuario = obtener(id);
        EstadoUsuario previo = usuario.getEstado();
        usuario.setEstado(req.estado());
        bitacora.registrar("CONFIGURACION", "ESTADO_USUARIO", "Usuario", id, previo.name(), req.estado().name());
        return UsuarioResponse.desde(usuario);
    }

    /** Quita el bloqueo automático por intentos fallidos antes de que venzan los 15 minutos. */
    @Transactional
    public UsuarioResponse desbloquear(Integer id) {
        Usuario usuario = obtener(id);
        usuario.setIntentosFallidos((short) 0);
        usuario.setBloqueadoHasta(null);
        bitacora.registrar("CONFIGURACION", "DESBLOQUEO_USUARIO", "Usuario", id, null, null);
        return UsuarioResponse.desde(usuario);
    }

    /** Asigna una clave temporal. Nunca se guarda ni se registra la clave en texto plano. */
    @Transactional
    public UsuarioResponse restablecerClave(Integer id, RestablecerClaveRequest req) {
        Usuario usuario = obtener(id);
        usuario.setClaveHash(passwordEncoder.encode(req.claveTemporal()));
        usuario.setIntentosFallidos((short) 0);
        usuario.setBloqueadoHasta(null);
        bitacora.registrar("CONFIGURACION", "RESTABLECER_CLAVE", "Usuario", id, null, null);
        return UsuarioResponse.desde(usuario);
    }

    @Transactional(readOnly = true)
    public Usuario obtener(Integer id) {
        return usuarioRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe un usuario con id " + id));
    }

    private Perfil perfilActivo(Integer idPerfil) {
        Perfil perfil = perfilService.obtener(idPerfil);
        if (perfil.getEstado() != EstadoRegistro.ACTIVO) {
            throw new ReglaNegocioException("El perfil seleccionado está inactivo", "idPerfil");
        }
        return perfil;
    }

    /** actual es null al crear; al editar, se ignoran los valores que el usuario ya tenía. */
    private void validarUnicos(Usuario actual, String nombreUsuario, String correo, String cedula) {
        if ((actual == null || !actual.getNombreUsuario().equals(nombreUsuario))
                && usuarioRepository.existsByNombreUsuario(nombreUsuario)) {
            throw new ReglaNegocioException("El nombre de usuario ya está en uso", "nombreUsuario");
        }
        if ((actual == null || !actual.getCorreo().equals(correo)) && usuarioRepository.existsByCorreo(correo)) {
            throw new ReglaNegocioException("El correo ya está registrado para otro usuario", "correo");
        }
        if ((actual == null || !actual.getCedula().equals(cedula)) && usuarioRepository.existsByCedula(cedula)) {
            throw new ReglaNegocioException("La cédula ya está registrada para otro usuario", "cedula");
        }
    }

    private boolean esUsuarioActual(Integer id) {
        return id.equals(usuarioActual.id());
    }
}
