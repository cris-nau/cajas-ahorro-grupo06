package com.grupo06.cajaahorro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.grupo06.cajaahorro.dto.CambioEstadoRegistroRequest;
import com.grupo06.cajaahorro.dto.TipoAportacionRequest;
import com.grupo06.cajaahorro.dto.TipoAportacionResponse;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.CategoriaAportacion;
import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.Naturaleza;
import com.grupo06.cajaahorro.model.Periodicidad;
import com.grupo06.cajaahorro.model.PlanCuentas;
import com.grupo06.cajaahorro.model.TipoAportacion;
import com.grupo06.cajaahorro.repository.PlanCuentasRepository;
import com.grupo06.cajaahorro.repository.TipoAportacionRepository;
import java.util.List;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;

/** RF-007: catálogo de tipos de aportación y sus cuentas contables. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TipoAportacionServiceTest {

    @Mock
    TipoAportacionRepository repo;
    @Mock
    PlanCuentasService planCuentasService;
    @Mock
    PlanCuentasRepository planCuentasRepo;
    @Mock
    BitacoraService bitacora;

    TipoAportacionService servicio;
    PlanCuentas aportaciones; // 3101 Aportaciones de socios, contrapartida Caja

    @BeforeEach
    void preparar() {
        servicio = new TipoAportacionService(repo, planCuentasService, planCuentasRepo, bitacora);
        PlanCuentas caja = cuenta(10, "1101", Naturaleza.ACTIVO, null);
        aportaciones = cuenta(20, "3101", Naturaleza.PATRIMONIO, caja);
        when(repo.save(any())).thenAnswer(i -> {
            TipoAportacion t = i.getArgument(0);
            t.setIdTipoAportacion(5);
            return t;
        });
    }

    @Test
    void creaUnTipoOrdinarioMensual() {
        TipoAportacionResponse r = servicio.crear(req("Aportación mensual", CategoriaAportacion.ORDINARIA,
                Periodicidad.MENSUAL, "10", true, 20));
        assertThat(r.estado()).isEqualTo(EstadoRegistro.ACTIVO);
        assertThat(r.montoMinimo()).isEqualByComparingTo("10.00");
        assertThat(r.codigoCuentaContable()).isEqualTo("3101");
    }

    @Test
    void rechazaNombreDuplicado() {
        when(repo.existsByNombreIgnoreCase("Aportación mensual")).thenReturn(true);
        assertThatThrownBy(() -> servicio.crear(req("Aportación mensual", CategoriaAportacion.ORDINARIA,
                Periodicidad.MENSUAL, "10", true, 20)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("Ya existe");
    }

    @Test
    void laPeriodicidadDebeCorresponderALaCategoria() {
        assertThatThrownBy(() -> servicio.crear(req("Cuota de ingreso", CategoriaAportacion.INGRESO,
                Periodicidad.MENSUAL, "20", true, 20))).hasMessageContaining("UNICA");
        assertThatThrownBy(() -> servicio.crear(req("Ordinaria", CategoriaAportacion.ORDINARIA,
                Periodicidad.UNICA, "10", false, 20))).hasMessageContaining("MENSUAL");
        assertThatThrownBy(() -> servicio.crear(req("Extra", CategoriaAportacion.EXTRAORDINARIA,
                Periodicidad.MENSUAL, "10", false, 20))).hasMessageContaining("EVENTUAL");
    }

    @Test
    void unMontoFijoDebeSerMayorQueCero() {
        assertThatThrownBy(() -> servicio.crear(req("Fija", CategoriaAportacion.ORDINARIA,
                Periodicidad.MENSUAL, "0", true, 20))).hasMessageContaining("mayor que cero");
    }

    @Test
    void laCuentaContableDebeSerDePatrimonioOIngresos() {
        cuenta(30, "1102", Naturaleza.ACTIVO, aportaciones);
        assertThatThrownBy(() -> servicio.crear(req("Mal", CategoriaAportacion.ORDINARIA,
                Periodicidad.MENSUAL, "10", false, 30))).hasMessageContaining("Patrimonio o de Ingresos");
    }

    @Test
    void laCuentaContableDebeSerDeUltimoNivel() {
        when(planCuentasRepo.existsByPadreIdCuentaContable(20)).thenReturn(true);
        assertThatThrownBy(() -> servicio.crear(req("Mal", CategoriaAportacion.ORDINARIA,
                Periodicidad.MENSUAL, "10", false, 20))).hasMessageContaining("último nivel");
    }

    @Test
    void laCuentaContableNecesitaContrapartida() {
        cuenta(40, "3102", Naturaleza.PATRIMONIO, null);
        assertThatThrownBy(() -> servicio.crear(req("Sin contrapartida", CategoriaAportacion.ORDINARIA,
                Periodicidad.MENSUAL, "10", false, 40))).hasMessageContaining("contrapartida");
    }

    @Test
    void laCuentaContableDebeEstarActiva() {
        aportaciones.setEstado(EstadoRegistro.INACTIVO);
        assertThatThrownBy(() -> servicio.crear(req("Mensual", CategoriaAportacion.ORDINARIA,
                Periodicidad.MENSUAL, "10", false, 20))).hasMessageContaining("inactiva");
    }

    @Test
    void noSeCambiaLaCuentaDeUnTipoConAportacionesRegistradas() {
        TipoAportacion tipo = existente();
        cuenta(50, "3103", Naturaleza.PATRIMONIO, aportaciones.getContrapartida());
        when(repo.tieneMovimientos(5)).thenReturn(true);

        assertThatThrownBy(() -> servicio.actualizar(5, req("Mensual", CategoriaAportacion.ORDINARIA,
                Periodicidad.MENSUAL, "10", true, 50))).hasMessageContaining("aportaciones registradas");
        assertThat(tipo.getCuentaContable().getCodigo()).isEqualTo("3101");
    }

    @Test
    void unTipoConAportacionesSiPuedeCambiarSuMonto() {
        existente();
        when(repo.tieneMovimientos(5)).thenReturn(true);
        TipoAportacionResponse r = servicio.actualizar(5, req("Mensual", CategoriaAportacion.ORDINARIA,
                Periodicidad.MENSUAL, "12.50", true, 20));
        assertThat(r.montoMinimo()).isEqualByComparingTo("12.50");
    }

    @Test
    void inactivarUnTipoLoSacaDeVentanillaSinBorrarlo() {
        existente();
        assertThat(servicio.cambiarEstado(5, new CambioEstadoRegistroRequest(EstadoRegistro.INACTIVO)).estado())
                .isEqualTo(EstadoRegistro.INACTIVO);
    }

    @Test
    void noSeActivaUnTipoConCuentaInactiva() {
        TipoAportacion tipo = existente();
        tipo.setEstado(EstadoRegistro.INACTIVO);
        aportaciones.setEstado(EstadoRegistro.INACTIVO);
        assertThatThrownBy(() -> servicio.cambiarEstado(5, new CambioEstadoRegistroRequest(EstadoRegistro.ACTIVO)))
                .isInstanceOf(ReglaNegocioException.class);
    }

    private TipoAportacion existente() {
        TipoAportacion t = new TipoAportacion();
        t.setIdTipoAportacion(5);
        t.setNombre("Mensual");
        t.setCategoria(CategoriaAportacion.ORDINARIA);
        t.setPeriodicidad(Periodicidad.MENSUAL);
        t.setMontoMinimo(new BigDecimal("10.00"));
        t.setEsMontoFijo(true);
        t.setCuentaContable(aportaciones);
        t.setEstado(EstadoRegistro.ACTIVO);
        when(repo.findById(5)).thenReturn(Optional.of(t));
        return t;
    }

    private TipoAportacionRequest req(String nombre, CategoriaAportacion categoria, Periodicidad periodicidad,
                                      String monto, boolean fijo, int idCuenta) {
        return new TipoAportacionRequest(nombre, categoria, periodicidad, new BigDecimal(monto), fijo, false, idCuenta);
    }

    private PlanCuentas cuenta(int id, String codigo, Naturaleza naturaleza, PlanCuentas contrapartida) {
        PlanCuentas c = new PlanCuentas();
        c.setIdCuentaContable(id);
        c.setCodigo(codigo);
        c.setNombre("Cuenta " + codigo);
        c.setNaturaleza(naturaleza);
        c.setContrapartida(contrapartida);
        c.setEstado(EstadoRegistro.ACTIVO);
        when(planCuentasService.obtener(id)).thenReturn(c);
        return c;
    }

    // ---------- Consultas ----------

    private TipoAportacion tipo(int id, String nombre, EstadoRegistro estado) {
        TipoAportacion t = new TipoAportacion();
        t.setIdTipoAportacion(id);
        t.setNombre(nombre);
        t.setCategoria(CategoriaAportacion.ORDINARIA);
        t.setPeriodicidad(Periodicidad.MENSUAL);
        t.setMontoMinimo(new BigDecimal("10.00"));
        t.setCuentaContable(aportaciones);
        t.setEstado(estado);
        return t;
    }

    @Test
    void enVentanillaSoloSeOfrecenLosTiposActivos() {
        when(repo.findByEstadoOrderByNombreAsc(EstadoRegistro.ACTIVO)).thenReturn(List.of(tipo(1, "Mensual", EstadoRegistro.ACTIVO)));

        assertThat(servicio.listar(true)).extracting(TipoAportacionResponse::nombre).containsExactly("Mensual");
        verify(repo, never()).findAllByOrderByNombreAsc();
    }

    @Test
    void laListaCompletaIncluyeLosInactivos() {
        when(repo.findAllByOrderByNombreAsc()).thenReturn(
                List.of(tipo(2, "Extraordinaria", EstadoRegistro.INACTIVO), tipo(1, "Mensual", EstadoRegistro.ACTIVO)));

        assertThat(servicio.listar(false)).extracting(TipoAportacionResponse::nombre, TipoAportacionResponse::estado)
                .containsExactly(tuple("Extraordinaria", EstadoRegistro.INACTIVO),
                        tuple("Mensual", EstadoRegistro.ACTIVO));
        verify(repo, never()).findByEstadoOrderByNombreAsc(any());
    }

    @Test
    void buscaUnTipoConSuCuentaYResponde404SiNoExiste() {
        when(repo.findById(1)).thenReturn(Optional.of(tipo(1, "Mensual", EstadoRegistro.ACTIVO)));
        when(repo.findById(99)).thenReturn(Optional.empty());

        TipoAportacionResponse r = servicio.buscarPorId(1);
        assertThat(r.codigoCuentaContable()).isEqualTo("3101");
        assertThat(r.idCuentaContable()).isEqualTo(20);
        assertThatThrownBy(() -> servicio.buscarPorId(99))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessage("No existe un tipo de aportación con id 99");
    }

    // ---------- Edición, periodicidad y estado ----------

    @Test
    void noRenombraUnTipoAUnNombreQueYaExiste() {
        TipoAportacion tipo = existente();
        when(repo.existsByNombreIgnoreCase("Extraordinaria")).thenReturn(true);

        assertThatThrownBy(() -> servicio.actualizar(5, req("Extraordinaria", CategoriaAportacion.ORDINARIA,
                Periodicidad.MENSUAL, "10", true, 20)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("Ya existe un tipo de aportación con ese nombre")
                .extracting("campo").isEqualTo("nombre");
        assertThat(tipo.getNombre()).isEqualTo("Mensual");
    }

    @Test
    void renombraUnTipoAUnNombreLibre() {
        TipoAportacion tipo = existente();

        TipoAportacionResponse r = servicio.actualizar(5, req("  Aportación mensual  ", CategoriaAportacion.ORDINARIA,
                Periodicidad.MENSUAL, "10", true, 20));

        assertThat(r.nombre()).isEqualTo("Aportación mensual");
        assertThat(tipo.getNombre()).isEqualTo("Aportación mensual");
        verify(repo).existsByNombreIgnoreCase("Aportación mensual");
    }

    @Test
    void cambiarSoloMayusculasDelNombrePropioNoEsDuplicado() {
        existente();

        assertThat(servicio.actualizar(5, req("MENSUAL", CategoriaAportacion.ORDINARIA, Periodicidad.MENSUAL,
                "10", true, 20)).nombre()).isEqualTo("MENSUAL");
        verify(repo, never()).existsByNombreIgnoreCase(any());
    }

    @Test
    void cambiaLaCuentaDeUnTipoSinAportacionesYLoRegistra() {
        TipoAportacion tipo = existente();
        cuenta(50, "3103", Naturaleza.PATRIMONIO, aportaciones.getContrapartida());

        TipoAportacionResponse r = servicio.actualizar(5, req("Mensual", CategoriaAportacion.ORDINARIA,
                Periodicidad.MENSUAL, "10", true, 50));

        assertThat(r.idCuentaContable()).isEqualTo(50);
        assertThat(r.codigoCuentaContable()).isEqualTo("3103");
        assertThat(tipo.getCuentaContable().getCodigo()).isEqualTo("3103");
        verify(bitacora).registrar(eq("CONFIGURACION"), eq("EDITAR_TIPO_APORTACION"), eq("TipoAportacion"), eq(5),
                any(), eq(r));
    }

    @Test
    void lasPeriodicidadesValidasDeCadaCategoriaSeAceptan() {
        assertThat(servicio.crear(req("Cuota de ingreso", CategoriaAportacion.INGRESO, Periodicidad.UNICA,
                "20", true, 20)).periodicidad()).isEqualTo(Periodicidad.UNICA);
        assertThat(servicio.crear(req("Extra única", CategoriaAportacion.EXTRAORDINARIA, Periodicidad.UNICA,
                "15", false, 20)).categoria()).isEqualTo(CategoriaAportacion.EXTRAORDINARIA);
        assertThat(servicio.crear(req("Extra eventual", CategoriaAportacion.EXTRAORDINARIA, Periodicidad.EVENTUAL,
                "15", false, 20)).periodicidad()).isEqualTo(Periodicidad.EVENTUAL);
    }

    @Test
    void activaUnTipoConSuCuentaActivaYLoRegistra() {
        TipoAportacion tipo = existente();
        tipo.setEstado(EstadoRegistro.INACTIVO);

        assertThat(servicio.cambiarEstado(5, new CambioEstadoRegistroRequest(EstadoRegistro.ACTIVO)).estado())
                .isEqualTo(EstadoRegistro.ACTIVO);
        verify(bitacora).registrar("CONFIGURACION", "ESTADO_TIPO_APORTACION", "TipoAportacion", 5, "INACTIVO", "ACTIVO");
    }

    @Test
    void elMensajeDeActivarConCuentaInactivaIndicaQueHacer() {
        TipoAportacion tipo = existente();
        tipo.setEstado(EstadoRegistro.INACTIVO);
        aportaciones.setEstado(EstadoRegistro.INACTIVO);

        assertThatThrownBy(() -> servicio.cambiarEstado(5, new CambioEstadoRegistroRequest(EstadoRegistro.ACTIVO)))
                .hasMessage("La cuenta contable del tipo está inactiva: actívela o asigne otra")
                .extracting("campo").isEqualTo("estado");
        assertThat(tipo.getEstado()).isEqualTo(EstadoRegistro.INACTIVO);
        verify(bitacora, never()).registrar(any(), any(), any(), any(), any(), any());
    }
}
