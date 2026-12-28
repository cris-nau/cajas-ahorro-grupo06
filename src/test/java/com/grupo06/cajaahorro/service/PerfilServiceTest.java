package com.grupo06.cajaahorro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.util.EnumSet;
import java.util.HashMap;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import com.grupo06.cajaahorro.dto.PerfilResponse;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;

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

    // ---------- Creación y consultas ----------

    @Test
    void creaUnPerfilActivoConElNombreNormalizado() {
        when(perfiles.save(any(Perfil.class))).thenAnswer(i -> {
            Perfil p = i.getArgument(0);
            p.setIdPerfil(7);
            return p;
        });

        PerfilResponse creado = servicio.crear(new PerfilRequest("  Cajero   nocturno ", " Turno de la noche ",
                Map.of(Modulo.SOCIOS, EnumSet.of(Accion.CONSULTAR), Modulo.MOVIMIENTOS, EnumSet.of(Accion.REGISTRAR))));

        assertThat(creado.idPerfil()).isEqualTo(7);
        assertThat(creado.nombre()).isEqualTo("CAJERO_NOCTURNO");
        assertThat(creado.descripcion()).isEqualTo("Turno de la noche");
        assertThat(creado.estado()).isEqualTo(EstadoRegistro.ACTIVO);
        assertThat(creado.permisos()).containsOnlyKeys(Modulo.SOCIOS, Modulo.MOVIMIENTOS);
        verify(perfiles).existsByNombreIgnoreCase("CAJERO_NOCTURNO");
        verify(bitacora).registrar("CONFIGURACION", "CREAR_PERFIL", "Perfil", 7, null, creado);
    }

    @Test
    void noCreaUnPerfilConUnNombreQueYaExiste() {
        when(perfiles.existsByNombreIgnoreCase("CAJERO")).thenReturn(true);

        assertThatThrownBy(() -> servicio.crear(new PerfilRequest("cajero", null, SIN_ADMINISTRAR)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("Ya existe un perfil con ese nombre")
                .extracting("campo").isEqualTo("nombre");
        verify(perfiles, never()).save(any());
    }

    @Test
    void noCreaUnPerfilSinNingunaAccion() {
        assertThatThrownBy(() -> servicio.crear(new PerfilRequest("Vacio", null, Map.of(Modulo.SOCIOS, EnumSet.noneOf(Accion.class)))))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("Debe asignar al menos un permiso");
        verify(perfiles, never()).save(any());
    }

    @Test
    void listaYBuscaPerfilesConSuMatriz() {
        when(perfiles.findById(2)).thenReturn(Optional.of(cajero));

        assertThat(servicio.listar()).extracting(PerfilResponse::nombre).containsExactly("ADMINISTRADOR", "CAJERO");
        assertThat(servicio.buscarPorId(2).permisos()).containsEntry(Modulo.SOCIOS, EnumSet.of(Accion.CONSULTAR));
    }

    @Test
    void buscarUnPerfilInexistenteResponde404() {
        when(perfiles.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.buscarPorId(99))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessage("No existe un perfil con id 99");
    }

    // ---------- Edición y cambio de estado ----------

    @Test
    void noRenombraUnPerfilAUnNombreQueYaExiste() {
        when(perfiles.existsByNombreIgnoreCase("ADMINISTRADOR")).thenReturn(true);

        assertThatThrownBy(() -> servicio.actualizar(2, new PerfilRequest("administrador", null, SIN_ADMINISTRAR)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("Ya existe un perfil con ese nombre")
                .extracting("campo").isEqualTo("nombre");
        assertThat(cajero.getNombre()).isEqualTo("CAJERO");
        verify(bitacora, never()).registrar(any(), any(), any(), any(), any(), any());
    }

    @Test
    void conservarElPermisoDeAdministrarNoExigeOtroAdministrador() {
        PerfilResponse r = servicio.actualizar(1, new PerfilRequest("Administrador", "Todo", CON_ADMINISTRAR));

        assertThat(r.descripcion()).isEqualTo("Todo");
        assertThat(admin.listaPermisos()).contains("USUARIOS:EDITAR");
        verify(perfiles, never()).findAll();
    }

    @Test
    void quitarElModuloDeUsuariosTambienCuentaComoPerderElPermiso() {
        assertThatThrownBy(() -> servicio.actualizar(1, new PerfilRequest("Administrador", null,
                Map.of(Modulo.SOCIOS, EnumSet.of(Accion.CONSULTAR)))))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("Es el único perfil con usuarios activos que puede administrar usuarios (USUARIOS:EDITAR): "
                        + "si se lo quita, nadie podría recuperar el acceso")
                .extracting("campo").isEqualTo("permisos");
        assertThat(admin.listaPermisos()).contains("USUARIOS:EDITAR");
    }

    @Test
    void unPerfilInactivoNoCuentaComoOtroAdministrador() {
        cajero.asignarMatriz(CON_ADMINISTRAR);
        cajero.setEstado(EstadoRegistro.INACTIVO);

        assertThatThrownBy(() -> servicio.actualizar(1, new PerfilRequest("Administrador", null, SIN_ADMINISTRAR)))
                .isInstanceOf(ReglaNegocioException.class)
                .extracting("campo").isEqualTo("permisos");
    }

    @Test
    void losModulosSinAccionesNoSeGuardan() {
        Map<Modulo, Set<Accion>> permisos = new HashMap<>();
        permisos.put(Modulo.SOCIOS, EnumSet.of(Accion.CONSULTAR));
        permisos.put(Modulo.REPORTES, null);

        servicio.actualizar(2, new PerfilRequest("Cajero", null, permisos));

        assertThat(cajero.listaPermisos()).containsExactly("SOCIOS:CONSULTAR");
    }

    @Test
    void unaMatrizSoloConModulosVaciosSeRechaza() {
        Map<Modulo, Set<Accion>> permisos = new HashMap<>();
        permisos.put(Modulo.SOCIOS, null);
        permisos.put(Modulo.REPORTES, EnumSet.noneOf(Accion.class));

        assertThatThrownBy(() -> servicio.actualizar(2, new PerfilRequest("Cajero", null, permisos)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("Debe asignar al menos un permiso");
        assertThat(cajero.listaPermisos()).containsExactly("SOCIOS:CONSULTAR");
    }

    @Test
    void inactivaUnPerfilSinUsuariosActivosYLoRegistra() {
        when(usuarios.existsByPerfilIdPerfilAndEstado(2, EstadoUsuario.ACTIVO)).thenReturn(false);

        PerfilResponse r = servicio.cambiarEstado(2, new CambioEstadoPerfilRequest(EstadoRegistro.INACTIVO));

        assertThat(r.estado()).isEqualTo(EstadoRegistro.INACTIVO);
        assertThat(cajero.getEstado()).isEqualTo(EstadoRegistro.INACTIVO);
        verify(bitacora).registrar("CONFIGURACION", "ESTADO_PERFIL", "Perfil", 2, "ACTIVO", "INACTIVO");
    }

    @Test
    void activarUnPerfilNoRevisaSusUsuarios() {
        cajero.setEstado(EstadoRegistro.INACTIVO);

        assertThat(servicio.cambiarEstado(2, new CambioEstadoPerfilRequest(EstadoRegistro.ACTIVO)).estado())
                .isEqualTo(EstadoRegistro.ACTIVO);
        verify(usuarios, never()).existsByPerfilIdPerfilAndEstado(2, EstadoUsuario.ACTIVO);
        verify(bitacora).registrar("CONFIGURACION", "ESTADO_PERFIL", "Perfil", 2, "INACTIVO", "ACTIVO");
    }
}
