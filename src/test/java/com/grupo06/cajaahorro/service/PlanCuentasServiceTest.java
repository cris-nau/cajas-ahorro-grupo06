package com.grupo06.cajaahorro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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
}
