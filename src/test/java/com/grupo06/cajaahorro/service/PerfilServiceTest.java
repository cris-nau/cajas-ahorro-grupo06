package com.grupo06.cajaahorro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.grupo06.cajaahorro.dto.CambioEstadoPerfilRequest;
import com.grupo06.cajaahorro.dto.PerfilRequest;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.Accion;
import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.EstadoUsuario;
import com.grupo06.cajaahorro.model.Modulo;
import com.grupo06.cajaahorro.model.Perfil;
import com.grupo06.cajaahorro.repository.PerfilRepository;
import com.grupo06.cajaahorro.repository.UsuarioRepository;

/** RF-002: matriz de permisos y protección contra quedarse sin administrador. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PerfilServiceTest {

    private static final Map<Modulo, Set<Accion>> SIN_ADMINISTRAR =
            Map.of(Modulo.USUARIOS, EnumSet.of(Accion.CONSULTAR));
    private static final Map<Modulo, Set<Accion>> CON_ADMINISTRAR =
            Map.of(Modulo.USUARIOS, EnumSet.of(Accion.CONSULTAR, Accion.EDITAR));

    @Mock
    PerfilRepository perfiles;
    @Mock
    UsuarioRepository usuarios;
    @Mock
    BitacoraService bitacora;

    PerfilService servicio;
    Perfil admin;
    Perfil cajero;

    @BeforeEach
    void preparar() {
        servicio = new PerfilService(perfiles, usuarios, bitacora);
        admin = perfil(1, "ADMINISTRADOR", CON_ADMINISTRAR);
        cajero = perfil(2, "CAJERO", Map.of(Modulo.SOCIOS, EnumSet.of(Accion.CONSULTAR)));
        when(perfiles.findAll()).thenReturn(List.of(admin, cajero));
        when(usuarios.existsByPerfilIdPerfilAndEstado(1, EstadoUsuario.ACTIVO)).thenReturn(true);
        when(usuarios.existsByPerfilIdPerfilAndEstado(2, EstadoUsuario.ACTIVO)).thenReturn(true);
    }

    @Test
    void guardaLaMatrizComoPermisosModuloAccion() {
        servicio.actualizar(2, new PerfilRequest("Cajero", null,
                Map.of(Modulo.SOCIOS, EnumSet.of(Accion.CONSULTAR, Accion.REGISTRAR))));
        assertThat(cajero.listaPermisos()).containsExactly("SOCIOS:CONSULTAR", "SOCIOS:REGISTRAR");
    }

    @Test
    void elNombreAdmiteTildesYSeNormaliza() {
        servicio.actualizar(2, new PerfilRequest("Comité de crédito", null, SIN_ADMINISTRAR));
        assertThat(cajero.getNombre()).isEqualTo("COMITÉ_DE_CRÉDITO");
    }

    /** Hallazgo 4: el sistema no puede quedarse sin nadie que administre usuarios. */
    @Test
    void noSeLeQuitaElPermisoDeAdministrarAlUnicoPerfilQueLoTiene() {
        assertThatThrownBy(() -> servicio.actualizar(1, new PerfilRequest("Administrador", null, SIN_ADMINISTRAR)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("único perfil");
        assertThat(admin.listaPermisos()).contains("USUARIOS:EDITAR");
    }

    @Test
    void siOtroPerfilConUsuariosAdministraSiSePuedeQuitar() {
        cajero.asignarMatriz(CON_ADMINISTRAR);
        servicio.actualizar(1, new PerfilRequest("Administrador", null, SIN_ADMINISTRAR));
        assertThat(admin.listaPermisos()).doesNotContain("USUARIOS:EDITAR");
    }

    @Test
    void unPerfilSinUsuariosActivosNoCuentaComoAdministrador() {
        cajero.asignarMatriz(CON_ADMINISTRAR);
        when(usuarios.existsByPerfilIdPerfilAndEstado(2, EstadoUsuario.ACTIVO)).thenReturn(false);
        assertThatThrownBy(() -> servicio.actualizar(1, new PerfilRequest("Administrador", null, SIN_ADMINISTRAR)))
                .isInstanceOf(ReglaNegocioException.class);
    }

    @Test
    void noSeInactivaUnPerfilConUsuariosActivos() {
        assertThatThrownBy(() -> servicio.cambiarEstado(2, new CambioEstadoPerfilRequest(EstadoRegistro.INACTIVO)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("usuarios activos");
    }

    private Perfil perfil(int id, String nombre, Map<Modulo, Set<Accion>> permisos) {
        Perfil p = new Perfil();
        p.setIdPerfil(id);
        p.setNombre(nombre);
        p.asignarMatriz(permisos);
        p.setEstado(EstadoRegistro.ACTIVO);
        when(perfiles.findById(id)).thenReturn(Optional.of(p));
        return p;
    }
}
