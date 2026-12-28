package com.grupo06.cajaahorro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.grupo06.cajaahorro.dto.CambioEstadoRegistroRequest;
import com.grupo06.cajaahorro.dto.PlanCuentasRequest;
import com.grupo06.cajaahorro.dto.PlanCuentasResponse;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.Naturaleza;
import com.grupo06.cajaahorro.model.PlanCuentas;
import com.grupo06.cajaahorro.repository.PlanCuentasRepository;
import com.grupo06.cajaahorro.repository.TipoAportacionRepository;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;

/** RF-003: jerarquía CUC-SEPS; no se borran ni recodifican cuentas con asientos. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PlanCuentasServiceTest {

    @Mock
    PlanCuentasRepository repo;
    @Mock
    TipoAportacionRepository tipos;
    @Mock
    BitacoraService bitacora;

    PlanCuentasService servicio;
    PlanCuentas activo;   // 1 ACTIVO
    PlanCuentas fondos;   // 11 Fondos disponibles
    PlanCuentas caja;     // 1101 Caja

    @BeforeEach
    void preparar() {
        servicio = new PlanCuentasService(repo, tipos, bitacora);
        activo = cuenta(1, "1", null, Naturaleza.ACTIVO);
        fondos = cuenta(2, "11", activo, Naturaleza.ACTIVO);
        caja = cuenta(3, "1101", fondos, Naturaleza.ACTIVO);
        when(repo.save(any())).thenAnswer(i -> {
            PlanCuentas c = i.getArgument(0);
            if (c.getIdCuentaContable() == null) {
                c.setIdCuentaContable(99);
            }
            return c;
        });
    }

    // ---------- Creación y jerarquía ----------

    @Test
    void creaCuentaDeGrupo() {
        PlanCuentasResponse r = servicio.crear(new PlanCuentasRequest("3", "Patrimonio", Naturaleza.PATRIMONIO, null, null));
        assertThat(r.nivel()).isEqualTo(1);
        assertThat(r.naturaleza()).isEqualTo(Naturaleza.PATRIMONIO);
        assertThat(r.estado()).isEqualTo(EstadoRegistro.ACTIVO);
    }

    @Test
    void elGrupoDebeCorresponderAlCucSeps() {
        assertThatThrownBy(() -> servicio.crear(new PlanCuentasRequest("2", "Activo", Naturaleza.ACTIVO, null, null)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("CUC-SEPS");
    }

    @Test
    void unaCuentaSinPadreTieneCodigoDeUnDigito() {
        assertThatThrownBy(() -> servicio.crear(new PlanCuentasRequest("11", "Fondos", Naturaleza.ACTIVO, null, null)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("un dígito");
    }

    @Test
    void laSubcuentaHeredaNaturalezaYSubeUnNivel() {
        PlanCuentasResponse r = servicio.crear(new PlanCuentasRequest("1102", "Bancos", null, 2, null));
        assertThat(r.nivel()).isEqualTo(3);
        assertThat(r.naturaleza()).isEqualTo(Naturaleza.ACTIVO);
        assertThat(r.codigoPadre()).isEqualTo("11");
    }

    @Test
    void elCodigoDeLaSubcuentaEmpiezaConElDelPadre() {
        assertThatThrownBy(() -> servicio.crear(new PlanCuentasRequest("2101", "Mal ubicada", null, 2, null)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("empezar con el código de su padre");
    }

    @Test
    void laSubcuentaNoPuedeCambiarDeNaturaleza() {
        assertThatThrownBy(() -> servicio.crear(new PlanCuentasRequest("1102", "Bancos", Naturaleza.PASIVO, 2, null)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("misma naturaleza");
    }

    @Test
    void noSeAgreganSubcuentasAUnaCuentaConAsientos() {
        when(repo.tieneAsientos(3)).thenReturn(true);
        assertThatThrownBy(() -> servicio.crear(new PlanCuentasRequest("110101", "Caja chica", null, 3, null)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("asientos");
    }

    @Test
    void rechazaCodigoDuplicado() {
        when(repo.existsByCodigo("1101")).thenReturn(true);
        assertThatThrownBy(() -> servicio.crear(new PlanCuentasRequest("1101", "Caja", null, 2, null)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("Ya existe");
    }

    @Test
    void rechazaPadreInactivo() {
        fondos.setEstado(EstadoRegistro.INACTIVO);
        assertThatThrownBy(() -> servicio.crear(new PlanCuentasRequest("1102", "Bancos", null, 2, null)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("padre está inactiva");
    }

    @Test
    void unaCuentaNoEsSuPropiaContrapartida() {
        assertThatThrownBy(() -> servicio.actualizar(3, new PlanCuentasRequest("1101", "Caja", null, 2, 3)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("propia contrapartida");
    }

    // ---------- Cuentas con asientos ----------

    @Test
    void noSeRecodificaUnaCuentaConAsientos() {
        when(repo.tieneAsientos(3)).thenReturn(true);
        assertThatThrownBy(() -> servicio.actualizar(3, new PlanCuentasRequest("1109", "Caja", null, 2, null)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("no se puede recodificar");
        assertThat(caja.getCodigo()).isEqualTo("1101");
    }

    @Test
    void unaCuentaConAsientosSiPuedeCambiarDeNombre() {
        when(repo.tieneAsientos(3)).thenReturn(true);
        PlanCuentasResponse r = servicio.actualizar(3, new PlanCuentasRequest("1101", "Caja general", null, 2, null));
        assertThat(r.nombre()).isEqualTo("Caja general");
        assertThat(r.codigo()).isEqualTo("1101");
    }

    @Test
    void noSeRecodificaUnaCuentaConSubcuentas() {
        when(repo.existsByPadreIdCuentaContable(2)).thenReturn(true);
        assertThatThrownBy(() -> servicio.actualizar(2, new PlanCuentasRequest("12", "Fondos", null, 1, null)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("subcuentas");
    }

    @Test
    void noSeEliminaUnaCuentaConAsientos() {
        when(repo.tieneAsientos(3)).thenReturn(true);
        assertThatThrownBy(() -> servicio.eliminar(3))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("tiene asientos contables");
        verify(repo, never()).delete(any());
    }

    @Test
    void noSeEliminaUnaCuentaUsadaPorUnTipoDeAportacion() {
        when(tipos.existsByCuentaContableIdCuentaContable(3)).thenReturn(true);
        assertThatThrownBy(() -> servicio.eliminar(3)).isInstanceOf(ReglaNegocioException.class);
        verify(repo, never()).delete(any());
    }

    @Test
    void seEliminaUnaCuentaSinUso() {
        servicio.eliminar(3);
        verify(repo).delete(caja);
    }

    // ---------- Estado y árbol ----------

    @Test
    void noSeInactivaUnaCuentaConSubcuentasActivas() {
        when(repo.existsByPadreIdCuentaContableAndEstado(2, EstadoRegistro.ACTIVO)).thenReturn(true);
        assertThatThrownBy(() -> servicio.cambiarEstado(2, new CambioEstadoRegistroRequest(EstadoRegistro.INACTIVO)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("subcuentas activas");
    }

    @Test
    void seInactivaUnaCuentaHojaSinUso() {
        assertThat(servicio.cambiarEstado(3, new CambioEstadoRegistroRequest(EstadoRegistro.INACTIVO)).estado())
                .isEqualTo(EstadoRegistro.INACTIVO);
    }

    @Test
    void elArbolAnidaLasSubcuentas() {
        when(repo.findAllByOrderByCodigoAsc()).thenReturn(List.of(activo, fondos, caja));
        List<PlanCuentasResponse> arbol = servicio.arbol();
        assertThat(arbol).hasSize(1);
        assertThat(arbol.get(0).subcuentas().get(0).codigo()).isEqualTo("11");
        assertThat(arbol.get(0).subcuentas().get(0).subcuentas().get(0).codigo()).isEqualTo("1101");
    }

    // ---------- Hallazgo 5: contrapartidas de último nivel ----------

    @Test
    void laContrapartidaDebeSerDeUltimoNivel() {
        when(repo.existsByPadreIdCuentaContable(2)).thenReturn(true);
        assertThatThrownBy(() -> servicio.crear(new PlanCuentasRequest("1102", "Bancos", null, 2, 2)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("último nivel");
    }

    @Test
    void noSeAgreganSubcuentasAUnaContrapartida() {
        when(repo.existsByContrapartidaIdCuentaContable(3)).thenReturn(true);
        assertThatThrownBy(() -> servicio.crear(new PlanCuentasRequest("110101", "Caja chica", null, 3, null)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("es contrapartida");
    }

    @Test
    void noSeAgreganSubcuentasAUnaCuentaDeTipoDeAportacion() {
        when(tipos.existsByCuentaContableIdCuentaContable(3)).thenReturn(true);
        assertThatThrownBy(() -> servicio.crear(new PlanCuentasRequest("110101", "Caja chica", null, 3, null)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("tipo de aportación");
    }

    private PlanCuentas cuenta(int id, String codigo, PlanCuentas padre, Naturaleza naturaleza) {
        PlanCuentas c = new PlanCuentas();
        c.setIdCuentaContable(id);
        c.setCodigo(codigo);
        c.setNombre("Cuenta " + codigo);
        c.setPadre(padre);
        c.setNivel((short) (padre == null ? 1 : padre.getNivel() + 1));
        c.setNaturaleza(naturaleza);
        c.setEstado(EstadoRegistro.ACTIVO);
        when(repo.findById(id)).thenReturn(Optional.of(c));
        return c;
    }

    // ---------- Consultas ----------

    @Test
    void filtraPorNaturalezaYEstado() {
        PlanCuentas pasivo = cuenta(4, "2", null, Naturaleza.PASIVO);
        PlanCuentas bancos = cuenta(5, "1102", fondos, Naturaleza.ACTIVO);
        bancos.setEstado(EstadoRegistro.INACTIVO);
        when(repo.findAllByOrderByCodigoAsc()).thenReturn(List.of(activo, fondos, caja, bancos, pasivo));

        assertThat(servicio.listar(null, false)).extracting(PlanCuentasResponse::codigo)
                .containsExactly("1", "11", "1101", "1102", "2");
        assertThat(servicio.listar(Naturaleza.ACTIVO, false)).extracting(PlanCuentasResponse::codigo)
                .containsExactly("1", "11", "1101", "1102");
        assertThat(servicio.listar(Naturaleza.ACTIVO, true)).extracting(PlanCuentasResponse::codigo)
                .containsExactly("1", "11", "1101");
        assertThat(servicio.listar(null, true)).extracting(PlanCuentasResponse::codigo)
                .containsExactly("1", "11", "1101", "2");
    }

    @Test
    void buscaUnaCuentaYResponde404SiNoExiste() {
        when(repo.findById(99)).thenReturn(Optional.empty());

        assertThat(servicio.buscarPorId(3).codigo()).isEqualTo("1101");
        assertThatThrownBy(() -> servicio.buscarPorId(99))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessage("No existe una cuenta contable con id 99");
    }

    // ---------- Edición: estructura, recodificación y jerarquía ----------

    private PlanCuentasRequest req(String codigo, String nombre, Naturaleza naturaleza, Integer padre, Integer contrapartida) {
        return new PlanCuentasRequest(codigo, nombre, naturaleza, padre, contrapartida);
    }

    @Test
    void editarUnGrupoSinCambiarSuEstructuraSoloCambiaElNombre() {
        PlanCuentasResponse r = servicio.actualizar(1, req("1", "  Activos  ", Naturaleza.ACTIVO, null, null));

        assertThat(r.nombre()).isEqualTo("Activos");
        assertThat(r.codigo()).isEqualTo("1");
        assertThat(r.nivel()).isEqualTo(1);
        verify(repo, never()).tieneAsientos(1);
        verify(bitacora).registrar(eq("CONFIGURACION"), eq("EDITAR_CUENTA_CONTABLE"), eq("PlanCuentas"), eq(1),
                any(), eq(r));
    }

    @Test
    void cambiarLaNaturalezaDeUnGrupoConAsientosSeRechaza() {
        when(repo.tieneAsientos(1)).thenReturn(true);

        assertThatThrownBy(() -> servicio.actualizar(1, req("1", "Activo", Naturaleza.PASIVO, null, null)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("La cuenta tiene asientos contables: no se puede recodificar, mover ni cambiar de "
                        + "naturaleza. Solo puede editar su nombre o su contrapartida")
                .extracting("campo").isEqualTo("codigo");
        assertThat(activo.getNaturaleza()).isEqualTo(Naturaleza.ACTIVO);
        verify(bitacora, never()).registrar(any(), any(), any(), any(), any(), any());
    }

    @Test
    void recodificaUnaCuentaSinAsientosNiSubcuentas() {
        PlanCuentasResponse r = servicio.actualizar(3, req("1109", "Caja general", null, 2, null));

        assertThat(r.codigo()).isEqualTo("1109");
        assertThat(r.nombre()).isEqualTo("Caja general");
        assertThat(r.nivel()).isEqualTo(3);
        assertThat(caja.getCodigo()).isEqualTo("1109");
        verify(repo).existsByCodigo("1109");
    }

    @Test
    void noRecodificaAUnCodigoQueYaExiste() {
        when(repo.existsByCodigo("1102")).thenReturn(true);

        assertThatThrownBy(() -> servicio.actualizar(3, req("1102", "Caja", null, 2, null)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("Ya existe una cuenta con el código 1102")
                .extracting("campo").isEqualTo("codigo");
        assertThat(caja.getCodigo()).isEqualTo("1101");
    }

    @Test
    void mueveUnaCuentaSinAsientosAOtroPadreConElMismoCodigo() {
        PlanCuentasResponse r = servicio.actualizar(3, req("1101", "Caja", null, 1, null));

        assertThat(r.codigoPadre()).isEqualTo("1");
        assertThat(r.nivel()).isEqualTo(2);
        assertThat(caja.getPadre()).isSameAs(activo);
    }

    @Test
    void unaCuentaNoPuedeSerSuPropioPadre() {
        assertThatThrownBy(() -> servicio.actualizar(3, req("1101", "Caja", null, 3, null)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("Una cuenta no puede ser su propio padre")
                .extracting("campo").isEqualTo("idCuentaPadre");
        assertThat(caja.getPadre()).isSameAs(fondos);
    }

    @Test
    void unaCuentaDeGrupoNecesitaNaturaleza() {
        assertThatThrownBy(() -> servicio.crear(req("4", "Gastos", null, null, null)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("La naturaleza es obligatoria en una cuenta de grupo")
                .extracting("campo").isEqualTo("naturaleza");
        verify(repo, never()).save(any());
    }

    @Test
    void elCodigoDeLaSubcuentaDebeSerMasLargoQueElDelPadre() {
        assertThatThrownBy(() -> servicio.crear(req("11", "Fondos bis", null, 2, null)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("El código de una subcuenta debe empezar con el código de su padre (11) y ser más largo")
                .extracting("campo").isEqualTo("codigo");
        verify(repo, never()).save(any());
    }

    @Test
    void laSubcuentaPuedeIndicarLaMismaNaturalezaQueSuPadre() {
        PlanCuentasResponse r = servicio.crear(req("1102", "Bancos", Naturaleza.ACTIVO, 2, null));

        assertThat(r.naturaleza()).isEqualTo(Naturaleza.ACTIVO);
        assertThat(r.nivel()).isEqualTo(3);
    }

    // ---------- Contrapartida ----------

    @Test
    void asignaUnaContrapartidaActivaDeUltimoNivel() {
        PlanCuentasResponse r = servicio.crear(req("1102", "Bancos", null, 2, 3));

        assertThat(r.idContrapartida()).isEqualTo(3);
        assertThat(r.codigoContrapartida()).isEqualTo("1101");
    }

    @Test
    void laContrapartidaNoPuedeEstarInactiva() {
        caja.setEstado(EstadoRegistro.INACTIVO);

        assertThatThrownBy(() -> servicio.crear(req("1102", "Bancos", null, 2, 3)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("La cuenta de contrapartida está inactiva")
                .extracting("campo").isEqualTo("idContrapartida");
        verify(repo, never()).save(any());
    }

    // ---------- Cambio de estado ----------

    @Test
    void noSeInactivaUnaCuentaQueEsContrapartidaDeOtrasActivas() {
        when(repo.existsByContrapartidaIdCuentaContableAndEstado(3, EstadoRegistro.ACTIVO)).thenReturn(true);

        assertThatThrownBy(() -> servicio.cambiarEstado(3, new CambioEstadoRegistroRequest(EstadoRegistro.INACTIVO)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("La cuenta es contrapartida de otras cuentas activas: cambie esa contrapartida primero")
                .extracting("campo").isEqualTo("estado");
        assertThat(caja.getEstado()).isEqualTo(EstadoRegistro.ACTIVO);
        verify(bitacora, never()).registrar(any(), any(), any(), any(), any(), any());
    }

    @Test
    void noSeInactivaUnaCuentaDeUnTipoDeAportacionActivo() {
        when(tipos.existsByCuentaContableIdCuentaContableAndEstado(3, EstadoRegistro.ACTIVO)).thenReturn(true);

        assertThatThrownBy(() -> servicio.cambiarEstado(3, new CambioEstadoRegistroRequest(EstadoRegistro.INACTIVO)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("La cuenta está asignada a un tipo de aportación activo");
        assertThat(caja.getEstado()).isEqualTo(EstadoRegistro.ACTIVO);
    }

    @Test
    void noSeActivaUnaCuentaConElPadreInactivo() {
        fondos.setEstado(EstadoRegistro.INACTIVO);
        caja.setEstado(EstadoRegistro.INACTIVO);

        assertThatThrownBy(() -> servicio.cambiarEstado(3, new CambioEstadoRegistroRequest(EstadoRegistro.ACTIVO)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("Primero active la cuenta padre 11")
                .extracting("campo").isEqualTo("estado");
        assertThat(caja.getEstado()).isEqualTo(EstadoRegistro.INACTIVO);
    }

    @Test
    void activaUnaCuentaConElPadreActivoYLoRegistra() {
        caja.setEstado(EstadoRegistro.INACTIVO);

        assertThat(servicio.cambiarEstado(3, new CambioEstadoRegistroRequest(EstadoRegistro.ACTIVO)).estado())
                .isEqualTo(EstadoRegistro.ACTIVO);
        verify(bitacora).registrar("CONFIGURACION", "ESTADO_CUENTA_CONTABLE", "PlanCuentas", 3, "INACTIVO", "ACTIVO");
    }

    @Test
    void activaUnaCuentaDeGrupoQueNoTienePadre() {
        activo.setEstado(EstadoRegistro.INACTIVO);

        assertThat(servicio.cambiarEstado(1, new CambioEstadoRegistroRequest(EstadoRegistro.ACTIVO)).estado())
                .isEqualTo(EstadoRegistro.ACTIVO);
    }

    // ---------- Eliminación ----------

    @Test
    void noSeEliminaUnaCuentaConSubcuentasNiUnaContrapartida() {
        when(repo.existsByPadreIdCuentaContable(2)).thenReturn(true);
        when(repo.existsByContrapartidaIdCuentaContable(3)).thenReturn(true);

        assertThatThrownBy(() -> servicio.eliminar(2))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("No se puede eliminar la cuenta porque tiene subcuentas. Puede inactivarla");
        assertThatThrownBy(() -> servicio.eliminar(3))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("No se puede eliminar la cuenta porque es contrapartida de otras cuentas. Puede inactivarla");
        verify(repo, never()).delete(any());
    }
}
