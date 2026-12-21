package com.grupo06.cajaahorro.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.PlanCuentas;
import com.grupo06.cajaahorro.model.TipoCuenta;
import com.grupo06.cajaahorro.model.TipoMovimiento;
import com.grupo06.cajaahorro.repository.PlanCuentasRepository;
import com.grupo06.cajaahorro.service.ConfiguracionMovimiento.Cuentas;

/** Partida doble de depósitos y retiros a partir del plan de cuentas. */
class ConfiguracionMovimientoPlanCuentasTest {

    private final PlanCuentasRepository plan = mock(PlanCuentasRepository.class);
    private final ConfiguracionMovimientoPlanCuentas config = new ConfiguracionMovimientoPlanCuentas(plan, "2101");
    private PlanCuentas caja;
    private PlanCuentas ahorros;
    private PlanCuentas aportes;

    @BeforeEach
    void preparar() {
        caja = cuenta(3, "1101", null);
        ahorros = cuenta(9, "2101", caja);
        aportes = cuenta(12, "3103", caja);
        when(plan.findByCodigo("2101")).thenReturn(Optional.of(ahorros));
        when(plan.findById(12)).thenReturn(Optional.of(aportes));
        when(plan.findById(99)).thenReturn(Optional.empty());
    }

    @Test
    void depositoDeAhorrosDebitaCajaYAcreditaDepositos() {
        assertThat(config.cuentas(TipoCuenta.AHORRO_VISTA, TipoMovimiento.DEPOSITO, null))
                .contains(new Cuentas(3, 9));
    }

    @Test
    void retiroDeAhorrosDebitaDepositosYAcreditaCaja() {
        assertThat(config.cuentas(TipoCuenta.AHORRO_VISTA, TipoMovimiento.RETIRO, null))
                .contains(new Cuentas(9, 3));
    }

    @Test
    void aportacionUsaLaCuentaDelTipoYSuContrapartida() {
        assertThat(config.cuentas(TipoCuenta.APORTACION, TipoMovimiento.DEPOSITO, 12)).contains(new Cuentas(3, 12));
        assertThat(config.cuentas(TipoCuenta.APORTACION, TipoMovimiento.RETIRO, 12)).contains(new Cuentas(12, 3));
    }

    @Test
    void sinCuentaDeAportacionOInexistenteNoHayMapeo() {
        assertThat(config.cuentas(TipoCuenta.APORTACION, TipoMovimiento.DEPOSITO, null)).isEmpty();
        assertThat(config.cuentas(TipoCuenta.APORTACION, TipoMovimiento.DEPOSITO, 99)).isEmpty();
    }

    @Test
    void cuentaOContrapartidaInactivaNoTieneMapeo() {
        caja.setEstado(EstadoRegistro.INACTIVO);
        assertThat(config.cuentas(TipoCuenta.AHORRO_VISTA, TipoMovimiento.DEPOSITO, null)).isEmpty();
        caja.setEstado(EstadoRegistro.ACTIVO);
        aportes.setEstado(EstadoRegistro.INACTIVO);
        assertThat(config.cuentas(TipoCuenta.APORTACION, TipoMovimiento.DEPOSITO, 12)).isEmpty();
    }

    @Test
    void cuentaSinContrapartidaNoTieneMapeo() {
        ahorros.setContrapartida(null);
        assertThat(config.cuentas(TipoCuenta.AHORRO_VISTA, TipoMovimiento.RETIRO, null)).isEmpty();
    }

    @Test
    void elLimiteDiarioEsElParametroDeRF004() {
        assertThat(config.codigoLimiteDiario()).isEqualTo("LIMITE_DIARIO_RETIRO");
    }

    private static PlanCuentas cuenta(int id, String codigo, PlanCuentas contrapartida) {
        PlanCuentas c = new PlanCuentas();
        c.setIdCuentaContable(id);
        c.setCodigo(codigo);
        c.setEstado(EstadoRegistro.ACTIVO);
        c.setContrapartida(contrapartida);
        return c;
    }
}
