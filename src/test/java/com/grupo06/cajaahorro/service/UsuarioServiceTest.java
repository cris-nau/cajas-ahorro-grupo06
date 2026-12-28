package com.grupo06.cajaahorro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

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

/** RF-001: gestión de usuarios internos. La clave se cifra con BCrypt real para comprobar que nunca se guarda en claro. */
@ExtendWith(MockitoExtension.class)
class UsuarioServiceTest {

    private static final int ADMIN = 1;
    private static final int ID = 5;
    private static final String CEDULA = "1710034065";
    private static final String OTRA_CEDULA = "0102030405";
    private static final String CLAVE = "Temporal2026";

    @Mock
    private UsuarioRepository repositorio;
    @Mock
    private PerfilService perfiles;
    @Mock
    private BitacoraService bitacora;
    @Mock
    private UsuarioActual usuarioActual;

    private final PasswordEncoder cifrador = new BCryptPasswordEncoder(4);
    private UsuarioService servicio;

    @BeforeEach
    void crearServicio() {
        servicio = new UsuarioService(repositorio, perfiles, cifrador, bitacora, usuarioActual);
    }

    private static Perfil perfil(int id, String nombre, EstadoRegistro estado) {
        Perfil p = new Perfil();
        p.setIdPerfil(id);
        p.setNombre(nombre);
        p.setEstado(estado);
        return p;
    }

    private static final Perfil CAJERO = perfil(2, "CAJERO", EstadoRegistro.ACTIVO);
    private static final Perfil CONTADOR = perfil(3, "CONTADOR", EstadoRegistro.ACTIVO);
    private static final Perfil INACTIVO = perfil(4, "AUDITOR", EstadoRegistro.INACTIVO);

    private static Usuario existente() {
        Usuario u = new Usuario();
        u.setIdUsuario(ID);
        u.setNombres("Ana Loja");
        u.setCedula(CEDULA);
        u.setNombreUsuario("aloja");
        u.setCorreo("aloja@caja.ec");
        u.setPerfil(CAJERO);
        u.setClaveHash("$2a$04$hashAnterior");
        u.setEstado(EstadoUsuario.ACTIVO);
        u.setIntentosFallidos((short) 0);
        u.setFechaCreacion(LocalDateTime.of(2026, 1, 5, 8, 0));
        return u;
    }

    private static UsuarioCrearRequest crearSolicitud(int idPerfil) {
        return new UsuarioCrearRequest("  Ana Loja ", CEDULA, " ALoja ", " ALoja@Caja.EC ", idPerfil, CLAVE);
    }

    private static UsuarioEditarRequest edicion(String nombreUsuario, String correo, String cedula, int idPerfil) {
        return new UsuarioEditarRequest("  Ana María Loja ", cedula, nombreUsuario, correo, idPerfil);
    }

    private void guardarAsignaElId() {
        when(repositorio.save(any(Usuario.class))).thenAnswer(i -> {
            Usuario u = i.getArgument(0);
            u.setIdUsuario(ID);
            return u;
        });
    }

    private Usuario guardado() {
        ArgumentCaptor<Usuario> captor = ArgumentCaptor.forClass(Usuario.class);
        verify(repositorio).save(captor.capture());
        return captor.getValue();
    }

    // ---------- crear ----------

    @Test
    void creaUnUsuarioActivoConLosDatosNormalizados() {
        when(perfiles.obtener(2)).thenReturn(CAJERO);
        guardarAsignaElId();
        LocalDateTime antes = LocalDateTime.now();

        UsuarioResponse creado = servicio.crear(crearSolicitud(2));

        Usuario u = guardado();
        assertThat(u.getNombres()).isEqualTo("Ana Loja");
        assertThat(u.getNombreUsuario()).isEqualTo("aloja");
        assertThat(u.getCorreo()).isEqualTo("aloja@caja.ec");
        assertThat(u.getCedula()).isEqualTo(CEDULA);
        assertThat(u.getPerfil()).isSameAs(CAJERO);
        assertThat(u.getEstado()).isEqualTo(EstadoUsuario.ACTIVO);
        assertThat(u.getIntentosFallidos()).isEqualTo((short) 0);
        assertThat(u.getBloqueadoHasta()).isNull();
        assertThat(u.getFechaCreacion()).isBetween(antes, LocalDateTime.now());
        assertThat(creado.idUsuario()).isEqualTo(ID);
        assertThat(creado.perfil()).isEqualTo("CAJERO");
        // Comprueba que se consultó la unicidad con los valores ya normalizados.
        verify(repositorio).existsByNombreUsuario("aloja");
        verify(repositorio).existsByCorreo("aloja@caja.ec");
        verify(repositorio).existsByCedula(CEDULA);
        verify(bitacora).registrar("CONFIGURACION", "CREAR_USUARIO", "Usuario", ID, null, creado);
    }

    @Test
    void guardaLaClaveTemporalSoloComoHashBcrypt() {
        when(perfiles.obtener(2)).thenReturn(CAJERO);
        guardarAsignaElId();

        UsuarioResponse creado = servicio.crear(crearSolicitud(2));

        String hash = guardado().getClaveHash();
        assertThat(hash).isNotEqualTo(CLAVE).doesNotContain(CLAVE).startsWith("$2a$");
        assertThat(cifrador.matches(CLAVE, hash)).isTrue();
        assertThat(cifrador.matches("OtraClave2026", hash)).isFalse();
        // Ni la respuesta ni la bitácora llevan la clave o su hash.
        assertThat(creado.toString()).doesNotContain(CLAVE).doesNotContain(hash);
    }

    @Test
    void rechazaUnNombreDeUsuarioEnUsoSinGuardar() {
        when(repositorio.existsByNombreUsuario("aloja")).thenReturn(true);

        assertThatThrownBy(() -> servicio.crear(crearSolicitud(2)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("El nombre de usuario ya está en uso")
                .extracting("campo").isEqualTo("nombreUsuario");
        verify(repositorio, never()).save(any());
        verifyNoInteractions(perfiles, bitacora);
    }

    @Test
    void rechazaUnCorreoRegistradoSinGuardar() {
        when(repositorio.existsByCorreo("aloja@caja.ec")).thenReturn(true);

        assertThatThrownBy(() -> servicio.crear(crearSolicitud(2)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("El correo ya está registrado para otro usuario")
                .extracting("campo").isEqualTo("correo");
        verify(repositorio, never()).save(any());
        verifyNoInteractions(bitacora);
    }

    @Test
    void rechazaUnaCedulaRegistradaSinGuardar() {
        when(repositorio.existsByCedula(CEDULA)).thenReturn(true);

        assertThatThrownBy(() -> servicio.crear(crearSolicitud(2)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("La cédula ya está registrada para otro usuario")
                .extracting("campo").isEqualTo("cedula");
        verify(repositorio, never()).save(any());
        verifyNoInteractions(bitacora);
    }

    @Test
    void noAsignaUnPerfilInactivo() {
        when(perfiles.obtener(4)).thenReturn(INACTIVO);

        assertThatThrownBy(() -> servicio.crear(crearSolicitud(4)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("El perfil seleccionado está inactivo")
                .extracting("campo").isEqualTo("idPerfil");
        verify(repositorio, never()).save(any());
        verifyNoInteractions(bitacora);
    }

    @Test
    void propagaElErrorDeUnPerfilInexistente() {
        when(perfiles.obtener(99)).thenThrow(new RecursoNoEncontradoException("No existe un perfil con id 99"));

        assertThatThrownBy(() -> servicio.crear(crearSolicitud(99)))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessage("No existe un perfil con id 99");
        verify(repositorio, never()).save(any());
    }

    // ---------- consultas ----------

    @Test
    void listaLosUsuariosEnElOrdenDelRepositorio() {
        Usuario segundo = existente();
        segundo.setIdUsuario(6);
        segundo.setNombreUsuario("bperez");
        when(repositorio.findAllByOrderByNombreUsuarioAsc()).thenReturn(List.of(existente(), segundo));

        assertThat(servicio.listar()).extracting(UsuarioResponse::idUsuario, UsuarioResponse::nombreUsuario)
                .containsExactly(tuple(ID, "aloja"), tuple(6, "bperez"));
    }

    @Test
    void buscaUnUsuarioPorId() {
        when(repositorio.findById(ID)).thenReturn(Optional.of(existente()));

        UsuarioResponse r = servicio.buscarPorId(ID);

        assertThat(r.nombreUsuario()).isEqualTo("aloja");
        assertThat(r.idPerfil()).isEqualTo(2);
        assertThat(r.estado()).isEqualTo(EstadoUsuario.ACTIVO);
    }

    @Test
    void respondeNoEncontradoSiElUsuarioNoExiste() {
        when(repositorio.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.buscarPorId(99))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessage("No existe un usuario con id 99");
    }

    // ---------- actualizar ----------

    @Test
    void editarSinCambiarIdentificadoresNoLosVuelveAValidar() {
        when(repositorio.findById(ID)).thenReturn(Optional.of(existente()));
        when(usuarioActual.id()).thenReturn(ADMIN);

        // Mismos valores con espacios y mayúsculas: tras normalizar son los del propio usuario.
        UsuarioResponse r = servicio.actualizar(ID, edicion(" ALOJA ", " ALoja@caja.ec", CEDULA, 2));

        assertThat(r.nombres()).isEqualTo("Ana María Loja");
        assertThat(r.nombreUsuario()).isEqualTo("aloja");
        verify(repositorio, never()).existsByNombreUsuario(anyString());
        verify(repositorio, never()).existsByCorreo(anyString());
        verify(repositorio, never()).existsByCedula(anyString());
        verifyNoInteractions(perfiles);
    }

    @Test
    void registraEnLaBitacoraLosValoresPrevioYNuevo() {
        when(repositorio.findById(ID)).thenReturn(Optional.of(existente()));
        when(usuarioActual.id()).thenReturn(ADMIN);

        UsuarioResponse nuevo = servicio.actualizar(ID, edicion("aloja", "aloja@caja.ec", CEDULA, 2));

        ArgumentCaptor<Object> previo = ArgumentCaptor.forClass(Object.class);
        verify(bitacora).registrar(eq("CONFIGURACION"), eq("EDITAR_USUARIO"), eq("Usuario"), eq(ID),
                previo.capture(), eq(nuevo));
        assertThat(((UsuarioResponse) previo.getValue()).nombres()).isEqualTo("Ana Loja");
        assertThat(nuevo.nombres()).isEqualTo("Ana María Loja");
    }

    @Test
    void validaLosIdentificadoresNuevosConSusValoresNormalizados() {
        when(repositorio.findById(ID)).thenReturn(Optional.of(existente()));
        when(usuarioActual.id()).thenReturn(ADMIN);

        UsuarioResponse r = servicio.actualizar(ID, edicion(" ANALOJA ", " Ana@Caja.ec ", OTRA_CEDULA, 2));

        verify(repositorio).existsByNombreUsuario("analoja");
        verify(repositorio).existsByCorreo("ana@caja.ec");
        verify(repositorio).existsByCedula(OTRA_CEDULA);
        assertThat(r.nombreUsuario()).isEqualTo("analoja");
        assertThat(r.correo()).isEqualTo("ana@caja.ec");
        assertThat(r.cedula()).isEqualTo(OTRA_CEDULA);
    }

    @Test
    void noPermiteTomarElNombreDeOtroUsuario() {
        Usuario u = existente();
        when(repositorio.findById(ID)).thenReturn(Optional.of(u));
        when(repositorio.existsByNombreUsuario("bperez")).thenReturn(true);

        assertThatThrownBy(() -> servicio.actualizar(ID, edicion("bperez", "aloja@caja.ec", CEDULA, 2)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("El nombre de usuario ya está en uso")
                .extracting("campo").isEqualTo("nombreUsuario");
        assertThat(u.getNombreUsuario()).isEqualTo("aloja");
        verifyNoInteractions(bitacora);
    }

    @Test
    void nadiePuedeCambiarSuPropioPerfil() {
        Usuario u = existente();
        when(repositorio.findById(ID)).thenReturn(Optional.of(u));
        when(usuarioActual.id()).thenReturn(ID);

        assertThatThrownBy(() -> servicio.actualizar(ID, edicion("aloja", "aloja@caja.ec", CEDULA, 3)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("No puede cambiar su propio perfil")
                .extracting("campo").isEqualTo("idPerfil");
        assertThat(u.getPerfil()).isSameAs(CAJERO);
        assertThat(u.getNombres()).isEqualTo("Ana Loja");
        verifyNoInteractions(perfiles, bitacora);
    }

    @Test
    void elUsuarioPuedeEditarSusDatosSiNoCambiaSuPerfil() {
        when(repositorio.findById(ID)).thenReturn(Optional.of(existente()));
        when(usuarioActual.id()).thenReturn(ID);

        UsuarioResponse r = servicio.actualizar(ID, edicion("aloja", "aloja@caja.ec", CEDULA, 2));

        assertThat(r.nombres()).isEqualTo("Ana María Loja");
        assertThat(r.perfil()).isEqualTo("CAJERO");
    }

    @Test
    void cambiaElPerfilDeOtroUsuarioAUnoActivo() {
        Usuario u = existente();
        when(repositorio.findById(ID)).thenReturn(Optional.of(u));
        when(usuarioActual.id()).thenReturn(ADMIN);
        when(perfiles.obtener(3)).thenReturn(CONTADOR);

        UsuarioResponse r = servicio.actualizar(ID, edicion("aloja", "aloja@caja.ec", CEDULA, 3));

        assertThat(u.getPerfil()).isSameAs(CONTADOR);
        assertThat(r.idPerfil()).isEqualTo(3);
        assertThat(r.perfil()).isEqualTo("CONTADOR");
    }

    @Test
    void noCambiaAUnPerfilInactivo() {
        Usuario u = existente();
        when(repositorio.findById(ID)).thenReturn(Optional.of(u));
        when(usuarioActual.id()).thenReturn(ADMIN);
        when(perfiles.obtener(4)).thenReturn(INACTIVO);

        assertThatThrownBy(() -> servicio.actualizar(ID, edicion("aloja", "aloja@caja.ec", CEDULA, 4)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("El perfil seleccionado está inactivo");
        assertThat(u.getPerfil()).isSameAs(CAJERO);
        verifyNoInteractions(bitacora);
    }

    @Test
    void editarUnUsuarioInexistenteResponde404() {
        when(repositorio.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.actualizar(99, edicion("aloja", "aloja@caja.ec", CEDULA, 2)))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessage("No existe un usuario con id 99");
    }

    // ---------- estado, desbloqueo y clave ----------

    @Test
    void cambiaElEstadoYLoRegistra() {
        Usuario u = existente();
        when(usuarioActual.id()).thenReturn(ADMIN);
        when(repositorio.findById(ID)).thenReturn(Optional.of(u));

        UsuarioResponse r = servicio.cambiarEstado(ID, new CambioEstadoUsuarioRequest(EstadoUsuario.BLOQUEADO));

        assertThat(u.getEstado()).isEqualTo(EstadoUsuario.BLOQUEADO);
        assertThat(r.estado()).isEqualTo(EstadoUsuario.BLOQUEADO);
        verify(bitacora).registrar("CONFIGURACION", "ESTADO_USUARIO", "Usuario", ID, "ACTIVO", "BLOQUEADO");
    }

    @Test
    void nadiePuedeCambiarSuPropioEstado() {
        when(usuarioActual.id()).thenReturn(ID);

        assertThatThrownBy(() -> servicio.cambiarEstado(ID, new CambioEstadoUsuarioRequest(EstadoUsuario.INACTIVO)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("No puede cambiar el estado de su propio usuario")
                .extracting("campo").isEqualTo("estado");
        verify(repositorio, never()).findById(any());
        verifyNoInteractions(bitacora);
    }

    @Test
    void cambiarElEstadoDeUnUsuarioInexistenteResponde404() {
        when(usuarioActual.id()).thenReturn(ADMIN);
        when(repositorio.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.cambiarEstado(99, new CambioEstadoUsuarioRequest(EstadoUsuario.ACTIVO)))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessage("No existe un usuario con id 99");
        verifyNoInteractions(bitacora);
    }

    @Test
    void desbloquearReiniciaLosIntentosYElBloqueo() {
        Usuario u = existente();
        u.setIntentosFallidos((short) 5);
        u.setBloqueadoHasta(LocalDateTime.now().plusMinutes(15));
        when(repositorio.findById(ID)).thenReturn(Optional.of(u));

        UsuarioResponse r = servicio.desbloquear(ID);

        assertThat(u.getIntentosFallidos()).isEqualTo((short) 0);
        assertThat(u.getBloqueadoHasta()).isNull();
        assertThat(r.intentosFallidos()).isZero();
        assertThat(r.bloqueadoHasta()).isNull();
        verify(bitacora).registrar("CONFIGURACION", "DESBLOQUEO_USUARIO", "Usuario", ID, null, null);
    }

    @Test
    void desbloquearUnUsuarioInexistenteResponde404() {
        when(repositorio.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.desbloquear(99))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessage("No existe un usuario con id 99");
        verifyNoInteractions(bitacora);
    }

    @Test
    void restablecerLaClaveGuardaSoloElHashYNoLaRegistra() {
        Usuario u = existente();
        u.setIntentosFallidos((short) 3);
        u.setBloqueadoHasta(LocalDateTime.now().plusMinutes(10));
        when(repositorio.findById(ID)).thenReturn(Optional.of(u));

        servicio.restablecerClave(ID, new RestablecerClaveRequest("Nueva2026x"));

        assertThat(u.getClaveHash()).isNotEqualTo("$2a$04$hashAnterior").doesNotContain("Nueva2026x");
        assertThat(cifrador.matches("Nueva2026x", u.getClaveHash())).isTrue();
        assertThat(u.getIntentosFallidos()).isEqualTo((short) 0);
        assertThat(u.getBloqueadoHasta()).isNull();
        // La bitácora deja constancia del cambio, pero sin la clave ni su hash.
        verify(bitacora).registrar("CONFIGURACION", "RESTABLECER_CLAVE", "Usuario", ID, null, null);
    }

    @Test
    void restablecerLaClaveDeUnUsuarioInexistenteResponde404() {
        when(repositorio.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.restablecerClave(99, new RestablecerClaveRequest("Nueva2026x")))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessage("No existe un usuario con id 99");
        verifyNoInteractions(bitacora);
    }
}
