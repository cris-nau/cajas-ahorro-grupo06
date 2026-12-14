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

    public AutenticacionService(UsuarioRepository usuarioRepository, PasswordEncoder passwordEncoder,
                                TokenService tokenService, BitacoraService bitacora, UsuarioActual usuarioActual) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.bitacora = bitacora;
        this.usuarioActual = usuarioActual;
    }

    /**
     * noRollbackFor: el contador de intentos y el bloqueo deben guardarse aunque se responda con error.
     */
    @Transactional(noRollbackFor = AutenticacionException.class)
    public LoginResponse login(LoginRequest req) {
        LocalDateTime ahora = LocalDateTime.now();
        Usuario usuario = usuarioRepository.findByNombreUsuario(req.nombreUsuario().trim().toLowerCase())
                .orElseThrow(() -> new AutenticacionException(HttpStatus.UNAUTHORIZED, CREDENCIALES_INVALIDAS));

        if (usuario.estaBloqueadoTemporalmente(ahora)) {
            throw bloqueado(usuario.getBloqueadoHasta());
        }
        if (usuario.getBloqueadoHasta() != null) {
            usuario.setBloqueadoHasta(null); // el bloqueo ya venció
        }

        if (!passwordEncoder.matches(req.clave(), usuario.getClaveHash())) {
            registrarFallo(usuario, ahora);
        }

        if (usuario.getEstado() != EstadoUsuario.ACTIVO) {
            throw new AutenticacionException(HttpStatus.FORBIDDEN,
                    "El usuario está " + usuario.getEstado().name().toLowerCase() + ". Contacte al administrador");
        }
        if (usuario.getPerfil().getEstado() != EstadoRegistro.ACTIVO) {
            throw new AutenticacionException(HttpStatus.FORBIDDEN,
                    "El perfil del usuario está inactivo. Contacte al administrador");
        }

        usuario.setIntentosFallidos((short) 0);
        TokenService.TokenEmitido token = tokenService.emitir(usuario);
        bitacora.registrarComo(usuario.getIdUsuario(), "SEGURIDAD", "INICIO_SESION", "Usuario",
                usuario.getIdUsuario(), null, null);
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
