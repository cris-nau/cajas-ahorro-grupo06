package com.grupo06.cajaahorro.service;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.grupo06.cajaahorro.dto.CambioEstadoPerfilRequest;
import com.grupo06.cajaahorro.dto.CatalogoPermisosResponse;
import com.grupo06.cajaahorro.dto.PerfilRequest;
import com.grupo06.cajaahorro.dto.PerfilResponse;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.Accion;
import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.EstadoUsuario;
import com.grupo06.cajaahorro.model.Modulo;
import com.grupo06.cajaahorro.model.Perfil;
import com.grupo06.cajaahorro.repository.PerfilRepository;
import com.grupo06.cajaahorro.repository.UsuarioRepository;

/** Perfiles y matriz de permisos (RF-002). Los cambios aplican desde el próximo inicio de sesión. */
@Service
public class PerfilService {

    /** Permiso necesario para devolverle a alguien sus permisos si se pierden. */
    static final String PERMISO_ADMINISTRAR = Modulo.USUARIOS.permiso(Accion.EDITAR);

    private final PerfilRepository perfilRepository;
    private final UsuarioRepository usuarioRepository;
    private final BitacoraService bitacora;

    public PerfilService(PerfilRepository perfilRepository, UsuarioRepository usuarioRepository,
                         BitacoraService bitacora) {
        this.perfilRepository = perfilRepository;
        this.usuarioRepository = usuarioRepository;
        this.bitacora = bitacora;
    }

    @Transactional
    public PerfilResponse crear(PerfilRequest req) {
        String nombre = normalizar(req.nombre());
        if (perfilRepository.existsByNombreIgnoreCase(nombre)) {
            throw new ReglaNegocioException("Ya existe un perfil con ese nombre", "nombre");
        }
        Perfil perfil = new Perfil();
        copiarDatos(req, perfil, nombre);
        perfil.setEstado(EstadoRegistro.ACTIVO);
        PerfilResponse creado = PerfilResponse.desde(perfilRepository.save(perfil));
        bitacora.registrar("CONFIGURACION", "CREAR_PERFIL", "Perfil", creado.idPerfil(), null, creado);
        return creado;
    }

    @Transactional(readOnly = true)
    public List<PerfilResponse> listar() {
        return perfilRepository.findAll().stream().map(PerfilResponse::desde).toList();
    }

    @Transactional(readOnly = true)
    public PerfilResponse buscarPorId(Integer id) {
        return PerfilResponse.desde(obtener(id));
    }

    @Transactional
    public PerfilResponse actualizar(Integer id, PerfilRequest req) {
        Perfil perfil = obtener(id);
        String nombre = normalizar(req.nombre());
        if (!perfil.getNombre().equalsIgnoreCase(nombre) && perfilRepository.existsByNombreIgnoreCase(nombre)) {
            throw new ReglaNegocioException("Ya existe un perfil con ese nombre", "nombre");
        }
        Set<Accion> accionesUsuarios = req.permisos().get(Modulo.USUARIOS);
        boolean administraAhora = accionesUsuarios != null && accionesUsuarios.contains(Accion.EDITAR);
        if (perfil.listaPermisos().contains(PERMISO_ADMINISTRAR) && !administraAhora) {
            validarQueQuedeAdministrador(id); // antes de modificar el perfil
        }
        PerfilResponse previo = PerfilResponse.desde(perfil);
        copiarDatos(req, perfil, nombre);
        PerfilResponse nuevo = PerfilResponse.desde(perfil);
        bitacora.registrar("CONFIGURACION", "EDITAR_PERFIL", "Perfil", id, previo, nuevo);
        return nuevo;
    }

    /** No se puede inactivar un perfil que todavía tiene usuarios activos. */
    @Transactional
    public PerfilResponse cambiarEstado(Integer id, CambioEstadoPerfilRequest req) {
        Perfil perfil = obtener(id);
        if (req.estado() == EstadoRegistro.INACTIVO
                && usuarioRepository.existsByPerfilIdPerfilAndEstado(id, EstadoUsuario.ACTIVO)) {
            throw new ReglaNegocioException(
                    "El perfil tiene usuarios activos: reasígnelos o desactívelos antes de inactivarlo", "estado");
        }
        EstadoRegistro previo = perfil.getEstado();
        perfil.setEstado(req.estado());
        bitacora.registrar("CONFIGURACION", "ESTADO_PERFIL", "Perfil", id, previo.name(), req.estado().name());
        return PerfilResponse.desde(perfil);
    }

    /**
     * Impide que el sistema se quede sin nadie capaz de administrar usuarios: al quitarle a un perfil
     * USUARIOS:EDITAR, otro perfil activo con usuarios activos debe conservar ese permiso.
     */
    private void validarQueQuedeAdministrador(Integer idPerfilQuePierde) {
        boolean quedaOtro = perfilRepository.findAll().stream()
                .filter(p -> !p.getIdPerfil().equals(idPerfilQuePierde))
                .filter(p -> p.getEstado() == EstadoRegistro.ACTIVO)
                .filter(p -> p.listaPermisos().contains(PERMISO_ADMINISTRAR))
                .anyMatch(p -> usuarioRepository.existsByPerfilIdPerfilAndEstado(p.getIdPerfil(), EstadoUsuario.ACTIVO));
        if (!quedaOtro) {
            throw new ReglaNegocioException("Es el único perfil con usuarios activos que puede administrar usuarios "
                    + "(" + PERMISO_ADMINISTRAR + "): si se lo quita, nadie podría recuperar el acceso", "permisos");
        }
    }

    public CatalogoPermisosResponse catalogo() {
        return new CatalogoPermisosResponse(Arrays.asList(Modulo.values()), Arrays.asList(Accion.values()));
    }

    /** Usado también por UsuarioService. */
    @Transactional(readOnly = true)
    public Perfil obtener(Integer id) {
        return perfilRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe un perfil con id " + id));
    }

    private void copiarDatos(PerfilRequest req, Perfil perfil, String nombre) {
        if (req.permisos().values().stream().allMatch(acciones -> acciones == null || acciones.isEmpty())) {
            throw new ReglaNegocioException("Debe asignar al menos un permiso", "permisos");
        }
        perfil.setNombre(nombre);
        perfil.setDescripcion(req.descripcion() == null ? null : req.descripcion().trim());
        perfil.asignarMatriz(req.permisos().entrySet().stream()
                .filter(e -> e.getValue() != null)
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)));
    }

    /** Los nombres de perfil se guardan en mayúsculas y con guion bajo: "Comite de Credito" -> COMITE_DE_CREDITO. */
    private String normalizar(String nombre) {
        return nombre.trim().replaceAll("\\s+", "_").toUpperCase(Locale.ROOT);
    }
}
