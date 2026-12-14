package com.grupo06.cajaahorro.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.grupo06.cajaahorro.dto.CambioClaveRequest;
import com.grupo06.cajaahorro.dto.LoginRequest;
import com.grupo06.cajaahorro.dto.LoginResponse;
import com.grupo06.cajaahorro.exception.AutenticacionException;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.EstadoUsuario;
import com.grupo06.cajaahorro.model.Usuario;
import com.grupo06.cajaahorro.repository.UsuarioRepository;

/** Inicio de sesión con bloqueo de 15 minutos tras 5 intentos fallidos seguidos (RNF-SEG-01). */
@Service
public class AutenticacionService {

    public static final int MAX_INTENTOS = 5;
    public static final int MINUTOS_BLOQUEO = 15;
    private static final String CREDENCIALES_INVALIDAS = "Usuario o clave incorrectos";
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final BitacoraService bitacora;
    private final UsuarioActual usuarioActual;
    /** Hash de una clave que nadie tiene, para verificar contra él cuando el usuario no existe. */
    private final String hashDeRelleno;

    public AutenticacionService(UsuarioRepository usuarioRepository, PasswordEncoder passwordEncoder,
                                TokenService tokenService, BitacoraService bitacora, UsuarioActual usuarioActual) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.bitacora = bitacora;
        this.usuarioActual = usuarioActual;
        this.hashDeRelleno = passwordEncoder.encode("usuario-inexistente-" + System.nanoTime());
    }

    /**
     * noRollbackFor: el contador de intentos y el bloqueo deben guardarse aunque se responda con error.
     */
    @Transactional(noRollbackFor = AutenticacionException.class)
    public LoginResponse login(LoginRequest req) {
        LocalDateTime ahora = LocalDateTime.now();
        Usuario usuario = usuarioRepository.buscarParaLogin(req.nombreUsuario().trim().toLowerCase())
                .orElse(null);
        if (usuario == null) {
            // Se verifica igual contra un hash de relleno para que la respuesta tarde lo mismo que con
            // un usuario real: así no se puede averiguar qué usuarios existen midiendo el tiempo.
            passwordEncoder.matches(req.clave(), hashDeRelleno);
            throw new AutenticacionException(HttpStatus.UNAUTHORIZED, CREDENCIALES_INVALIDAS);
        }

        if (usuario.estaBloqueadoTemporalmente(ahora)) {
            throw bloqueado(usuario.getBloqueadoHasta());
        }
        if (usuario.getBloqueadoHasta() != null) {
            usuario.setBloqueadoHasta(null); // el bloqueo ya venció
        }

        if (!passwordEncoder.matches(req.clave(), usuario.getClaveHash())) {
            registrarFallo(usuario, ahora);
        }

        validarHabilitado(usuario);
        usuario.setIntentosFallidos((short) 0);
        bitacora.registrarComo(usuario.getIdUsuario(), "SEGURIDAD", "INICIO_SESION", "Usuario",
                usuario.getIdUsuario(), null, null);
        return respuesta(usuario);
    }

    /**
     * Entrega un token nuevo de 10 minutos a quien tiene una sesión vigente (RNF-SEG-06). El cliente lo
     * llama mientras el usuario trabaja; si pasan 10 minutos sin actividad, el token vence y hay que
     * iniciar sesión otra vez. Vuelve a leer el usuario, así que un usuario desactivado o bloqueado no
     * puede renovar y los cambios de permisos se aplican en la renovación.
     */
    @Transactional(readOnly = true)
    public LoginResponse renovar() {
        Usuario usuario = usuarioRepository.findById(usuarioActual.id())
                .orElseThrow(() -> new AutenticacionException(HttpStatus.UNAUTHORIZED, "La sesión ya no es válida"));
        if (usuario.estaBloqueadoTemporalmente(LocalDateTime.now())) {
            throw bloqueado(usuario.getBloqueadoHasta());
        }
        validarHabilitado(usuario);
        return respuesta(usuario);
    }

    private void validarHabilitado(Usuario usuario) {
        if (usuario.getEstado() != EstadoUsuario.ACTIVO) {
            throw new AutenticacionException(HttpStatus.FORBIDDEN,
                    "El usuario está " + usuario.getEstado().name().toLowerCase() + ". Contacte al administrador");
        }
        if (usuario.getPerfil().getEstado() != EstadoRegistro.ACTIVO) {
            throw new AutenticacionException(HttpStatus.FORBIDDEN,
                    "El perfil del usuario está inactivo. Contacte al administrador");
        }
    }

    private LoginResponse respuesta(Usuario usuario) {
        TokenService.TokenEmitido token = tokenService.emitir(usuario);
        return new LoginResponse(token.valor(), "Bearer", token.expiraEn(), usuario.getIdUsuario(),
                usuario.getNombreUsuario(), usuario.getPerfil().getNombre(), usuario.getPerfil().listaPermisos());
    }

    /** El usuario autenticado cambia su propia clave (por ejemplo, la temporal). */
    @Transactional
    public void cambiarClave(CambioClaveRequest req) {
        Usuario usuario = usuarioRepository.findById(usuarioActual.id())
                .orElseThrow(() -> new RecursoNoEncontradoException("El usuario de la sesión ya no existe"));
        if (!passwordEncoder.matches(req.claveActual(), usuario.getClaveHash())) {
            throw new ReglaNegocioException("La clave actual no es correcta", "claveActual");
        }
        if (req.claveActual().equals(req.claveNueva())) {
            throw new ReglaNegocioException("La clave nueva debe ser distinta de la actual", "claveNueva");
        }
        usuario.setClaveHash(passwordEncoder.encode(req.claveNueva()));
        bitacora.registrar("SEGURIDAD", "CAMBIO_CLAVE", "Usuario", usuario.getIdUsuario(), null, null);
    }

    private void registrarFallo(Usuario usuario, LocalDateTime ahora) {
        int intentos = usuario.getIntentosFallidos() + 1;
        if (intentos >= MAX_INTENTOS) {
            usuario.setIntentosFallidos((short) 0);
            usuario.setBloqueadoHasta(ahora.plusMinutes(MINUTOS_BLOQUEO));
            bitacora.registrarComo(usuario.getIdUsuario(), "SEGURIDAD", "BLOQUEO_POR_INTENTOS", "Usuario",
                    usuario.getIdUsuario(), null, Map.of("bloqueadoHasta", usuario.getBloqueadoHasta().toString()));
            throw bloqueado(usuario.getBloqueadoHasta());
        }
        usuario.setIntentosFallidos((short) intentos);
        // Mismo mensaje que para un usuario inexistente: no revela qué nombres de usuario existen.
        throw new AutenticacionException(HttpStatus.UNAUTHORIZED, CREDENCIALES_INVALIDAS);
    }

    private AutenticacionException bloqueado(LocalDateTime hasta) {
        return new AutenticacionException(HttpStatus.LOCKED,
                "Usuario bloqueado por " + MAX_INTENTOS + " intentos fallidos. Intente nuevamente después de las "
                        + hasta.format(HORA));
    }
}
