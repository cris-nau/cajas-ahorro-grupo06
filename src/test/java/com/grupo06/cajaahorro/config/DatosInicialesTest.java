package com.grupo06.cajaahorro.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.grupo06.cajaahorro.model.EstadoUsuario;
import com.grupo06.cajaahorro.model.Usuario;
import com.grupo06.cajaahorro.repository.ParametroRepository;
import com.grupo06.cajaahorro.repository.PerfilRepository;
import com.grupo06.cajaahorro.repository.PlanCuentasRepository;
import com.grupo06.cajaahorro.repository.TipoAportacionRepository;
import com.grupo06.cajaahorro.repository.UsuarioRepository;

/** Una base de desarrollo reutilizada en producción no debe conservar cuentas con clave pública. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DatosInicialesTest {

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);

    @Mock
    PerfilRepository perfiles;
    @Mock
    UsuarioRepository usuarios;
    @Mock
    PlanCuentasRepository plan;
    @Mock
    ParametroRepository parametros;
    @Mock
    TipoAportacionRepository tipos;

    DatosIniciales datos;

    @BeforeEach
    void preparar() {
        MockEnvironment prod = new MockEnvironment();
        prod.setActiveProfiles(ValidadorEntorno.PERFIL_PRODUCCION);
        datos = new DatosIniciales(perfiles, usuarios, plan, parametros, tipos, encoder, prod,
                "OtraClave2027", false, "Demo2026");
        when(usuarios.findByNombreUsuario(anyString())).thenReturn(Optional.empty());
    }

    @Test
    void rechazaUnUsuarioDePruebaConSuClavePublica() {
        existe("cajero", "Demo2026", EstadoUsuario.ACTIVO);
        assertThatThrownBy(datos::rechazarCuentasDeEjemplo)
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("[cajero]");
    }

    @Test
    void rechazaAlAdminConLaClaveDeEjemplo() {
        existe("admin", "Admin2026", EstadoUsuario.ACTIVO);
        assertThatThrownBy(datos::rechazarCuentasDeEjemplo).hasMessageContaining("admin");
    }

    @Test
    void aceptaUsuariosDePruebaConClaveCambiada() {
        existe("cajero", "ClaveNueva2027", EstadoUsuario.ACTIVO);
        assertThatCode(datos::rechazarCuentasDeEjemplo).doesNotThrowAnyException();
    }

    @Test
    void aceptaUsuariosDePruebaDesactivados() {
        existe("comite", "Demo2026", EstadoUsuario.INACTIVO);
        assertThatCode(datos::rechazarCuentasDeEjemplo).doesNotThrowAnyException();
    }

    private void existe(String nombre, String clave, EstadoUsuario estado) {
        Usuario u = new Usuario();
        u.setNombreUsuario(nombre);
        u.setClaveHash(encoder.encode(clave));
        u.setEstado(estado);
        when(usuarios.findByNombreUsuario(nombre)).thenReturn(Optional.of(u));
    }
}
