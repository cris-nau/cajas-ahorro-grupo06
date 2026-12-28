package com.grupo06.cajaahorro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.grupo06.cajaahorro.dto.LoginRequest;
import com.grupo06.cajaahorro.dto.LoginResponse;
import com.grupo06.cajaahorro.exception.AutenticacionException;
import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.EstadoUsuario;
import com.grupo06.cajaahorro.model.Perfil;
import com.grupo06.cajaahorro.model.Usuario;
import com.grupo06.cajaahorro.repository.UsuarioRepository;
import com.grupo06.cajaahorro.dto.CambioClaveRequest;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;

/** RNF-SEG-01: bloqueo de 15 minutos tras 5 intentos fallidos consecutivos. */
@ExtendWith(MockitoExtension.class)
class AutenticacionServiceTest {

    private static final String CLAVE = "Cajero2026";
    // BCrypt con costo bajo para que la prueba sea rápida; el formato del hash es el mismo.
    private final PasswordEncoder encoder = spy(new BCryptPasswordEncoder(4));

    @Mock
    UsuarioRepository repo;
    @Mock
    TokenService tokenService;
    @Mock
    BitacoraService bitacora;
    @Mock
    UsuarioActual usuarioActual;

    AutenticacionService servicio;
    Usuario usuario;

    @BeforeEach
    void preparar() {
        servicio = new AutenticacionService(repo, encoder, tokenService, bitacora, usuarioActual);
        Perfil perfil = new Perfil();
        perfil.setNombre("CAJERO");
        perfil.setPermisos("SOCIOS:CONSULTAR");
        perfil.setEstado(EstadoRegistro.ACTIVO);
        usuario = new Usuario();
        usuario.setIdUsuario(3);
        usuario.setNombreUsuario("cajero");
        usuario.setPerfil(perfil);
        usuario.setClaveHash(encoder.encode(CLAVE));
        usuario.setEstado(EstadoUsuario.ACTIVO);
        usuario.setIntentosFallidos((short) 0);
        lenient().when(usuarioActual.id()).thenReturn(3);
        lenient().when(repo.findById(3)).thenReturn(Optional.of(usuario));
        lenient().when(repo.buscarParaLogin("cajero")).thenReturn(Optional.of(usuario));
    }

    @Test
    void laClaveSeGuardaComoHashBCrypt() {
        assertThat(usuario.getClaveHash()).startsWith("$2a$").doesNotContain(CLAVE);
    }

    @Test
    void loginCorrectoDevuelveTokenYReiniciaIntentos() {
        usuario.setIntentosFallidos((short) 3);
        when(tokenService.emitir(usuario)).thenReturn(new TokenService.TokenEmitido("token", Instant.now()));

        LoginResponse r = servicio.login(new LoginRequest("cajero", CLAVE));

        assertThat(r.token()).isEqualTo("token");
        assertThat(r.tipo()).isEqualTo("Bearer");
        assertThat(usuario.getIntentosFallidos()).isZero();
    }

    @Test
    void elNombreDeUsuarioNoDistingueMayusculas() {
        when(tokenService.emitir(usuario)).thenReturn(new TokenService.TokenEmitido("token", Instant.now()));
        assertThat(servicio.login(new LoginRequest("  CAJERO ", CLAVE)).token()).isEqualTo("token");
    }

    @Test
    void claveIncorrectaResponde401YSumaUnIntento() {
        assertThatThrownBy(() -> servicio.login(new LoginRequest("cajero", "Incorrecta1")))
                .isInstanceOf(AutenticacionException.class)
                .extracting("estado").isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(usuario.getIntentosFallidos()).isEqualTo((short) 1);
        assertThat(usuario.getBloqueadoHasta()).isNull();
    }

    @Test
    void usuarioInexistenteRecibeElMismoMensajeQueClaveIncorrecta() {
        when(repo.buscarParaLogin("nadie")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> servicio.login(new LoginRequest("nadie", "Incorrecta1")))
                .hasMessage("Usuario o clave incorrectos");
        assertThatThrownBy(() -> servicio.login(new LoginRequest("cajero", "Incorrecta1")))
                .hasMessage("Usuario o clave incorrectos");
    }

    @Test
    void elQuintoFalloBloquea15Minutos() {
        for (int i = 1; i <= 4; i++) {
            assertThatThrownBy(() -> servicio.login(new LoginRequest("cajero", "Incorrecta1")))
                    .extracting("estado").isEqualTo(HttpStatus.UNAUTHORIZED);
        }
        LocalDateTime antes = LocalDateTime.now();

        assertThatThrownBy(() -> servicio.login(new LoginRequest("cajero", "Incorrecta1")))
                .isInstanceOf(AutenticacionException.class)
                .hasMessageContaining("bloqueado")
                .extracting("estado").isEqualTo(HttpStatus.LOCKED);

        assertThat(usuario.getBloqueadoHasta())
                .isAfterOrEqualTo(antes.plusMinutes(15))
                .isBefore(antes.plusMinutes(16));
        verify(bitacora).registrarComo(eq(3), eq("SEGURIDAD"), eq("BLOQUEO_POR_INTENTOS"), anyString(), any(),
                any(), any());
    }

    @Test
    void bloqueadoNoEntraNiConLaClaveCorrecta() {
        usuario.setBloqueadoHasta(LocalDateTime.now().plusMinutes(10));

        assertThatThrownBy(() -> servicio.login(new LoginRequest("cajero", CLAVE)))
                .extracting("estado").isEqualTo(HttpStatus.LOCKED);
        verify(tokenService, never()).emitir(any());
    }

    @Test
    void alVencerElBloqueoPuedeEntrar() {
        usuario.setBloqueadoHasta(LocalDateTime.now().minusMinutes(1));
        when(tokenService.emitir(usuario)).thenReturn(new TokenService.TokenEmitido("token", Instant.now()));

        assertThat(servicio.login(new LoginRequest("cajero", CLAVE)).token()).isEqualTo("token");
        assertThat(usuario.getBloqueadoHasta()).isNull();
    }

    @Test
    void usuarioInactivoRecibe403() {
        usuario.setEstado(EstadoUsuario.INACTIVO);
        assertThatThrownBy(() -> servicio.login(new LoginRequest("cajero", CLAVE)))
                .extracting("estado").isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void perfilInactivoRecibe403() {
        usuario.getPerfil().setEstado(EstadoRegistro.INACTIVO);
        assertThatThrownBy(() -> servicio.login(new LoginRequest("cajero", CLAVE)))
                .extracting("estado").isEqualTo(HttpStatus.FORBIDDEN);
    }

    // ---------- Hallazgo 6: tiempo de respuesta ----------

    @Test
    void conUsuarioInexistenteTambienSeVerificaUnaClaveBCrypt() {
        when(repo.buscarParaLogin("nadie")).thenReturn(Optional.empty());
        org.mockito.Mockito.clearInvocations(encoder);

        assertThatThrownBy(() -> servicio.login(new LoginRequest("nadie", "Incorrecta1")))
                .extracting("estado").isEqualTo(HttpStatus.UNAUTHORIZED);
        verify(encoder, times(1)).matches(eq("Incorrecta1"), anyString());
    }

    // ---------- Hallazgo 8: renovación por actividad (RNF-SEG-06) ----------

    @Test
    void renovarEntregaUnTokenNuevoConLosPermisosActuales() {
        usuario.getPerfil().setPermisos("SOCIOS:CONSULTAR,SOCIOS:REGISTRAR");
        when(tokenService.emitir(usuario)).thenReturn(new TokenService.TokenEmitido("nuevo", Instant.now()));

        LoginResponse r = servicio.renovar();

        assertThat(r.token()).isEqualTo("nuevo");
        assertThat(r.permisos()).containsExactlyInAnyOrder("SOCIOS:CONSULTAR", "SOCIOS:REGISTRAR");
    }

    @Test
    void unUsuarioDesactivadoNoPuedeRenovar() {
        usuario.setEstado(EstadoUsuario.INACTIVO);
        assertThatThrownBy(() -> servicio.renovar()).extracting("estado").isEqualTo(HttpStatus.FORBIDDEN);
        verify(tokenService, never()).emitir(any());
    }

    @Test
    void unUsuarioBloqueadoNoPuedeRenovar() {
        usuario.setBloqueadoHasta(LocalDateTime.now().plusMinutes(5));
        assertThatThrownBy(() -> servicio.renovar()).extracting("estado").isEqualTo(HttpStatus.LOCKED);
    }

    @Test
    void renovarSinUsuarioEnLaBaseResponde401() {
        when(repo.findById(3)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.renovar())
                .isInstanceOf(AutenticacionException.class)
                .hasMessage("La sesión ya no es válida")
                .extracting("estado").isEqualTo(HttpStatus.UNAUTHORIZED);
        verify(tokenService, never()).emitir(any());
    }

    // ---------- Cambio de la propia clave (RF-001) ----------

    @Test
    void cambiaLaClaveGuardandoSoloElHashNuevo() {
        String anterior = usuario.getClaveHash();

        servicio.cambiarClave(new CambioClaveRequest(CLAVE, "Nueva2026x"));

        assertThat(usuario.getClaveHash()).isNotEqualTo(anterior).doesNotContain("Nueva2026x");
        assertThat(encoder.matches("Nueva2026x", usuario.getClaveHash())).isTrue();
        assertThat(encoder.matches(CLAVE, usuario.getClaveHash())).isFalse();
        verify(bitacora).registrar("SEGURIDAD", "CAMBIO_CLAVE", "Usuario", 3, null, null);
    }

    @Test
    void noCambiaLaClaveSiLaActualEsIncorrecta() {
        String anterior = usuario.getClaveHash();

        assertThatThrownBy(() -> servicio.cambiarClave(new CambioClaveRequest("Equivocada1", "Nueva2026x")))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("La clave actual no es correcta")
                .extracting("campo").isEqualTo("claveActual");
        assertThat(usuario.getClaveHash()).isEqualTo(anterior);
        verify(bitacora, never()).registrar(any(), any(), any(), any(), any(), any());
    }

    @Test
    void laClaveNuevaDebeSerDistintaDeLaActual() {
        String anterior = usuario.getClaveHash();

        assertThatThrownBy(() -> servicio.cambiarClave(new CambioClaveRequest(CLAVE, CLAVE)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("La clave nueva debe ser distinta de la actual")
                .extracting("campo").isEqualTo("claveNueva");
        assertThat(usuario.getClaveHash()).isEqualTo(anterior);
    }

    @Test
    void cambiarLaClaveSinUsuarioEnLaBaseResponde404() {
        when(repo.findById(3)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.cambiarClave(new CambioClaveRequest(CLAVE, "Nueva2026x")))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessage("El usuario de la sesión ya no existe");
    }
}
