package com.grupo06.cajaahorro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.PlanCuentas;
import com.grupo06.cajaahorro.repository.PlanCuentasRepository;
import com.grupo06.cajaahorro.service.ConfiguracionCredito.Cuentas;

/** RF-003 y RF-018: las cuentas de los créditos salen del plan de cuentas por su código CUC-SEPS. */
class ConfiguracionCreditoTest {

    private final PlanCuentasRepository plan = mock(PlanCuentasRepository.class);

    /** Mismos códigos que application.properties: intereses y mora usan la misma cuenta. */
    private final ConfiguracionCredito configuracion =
            new ConfiguracionCredito(plan, "1101", "1402", "2101", "5104", "5104");

    @BeforeEach
    void sinCuentas() {
        when(plan.findByCodigo(anyString())).thenReturn(Optional.empty());
    }

    private void cuenta(int id, String codigo, EstadoRegistro estado) {
        PlanCuentas c = new PlanCuentas();
        c.setIdCuentaContable(id);
        c.setCodigo(codigo);
        c.setEstado(estado);
        when(plan.findByCodigo(codigo)).thenReturn(Optional.of(c));
    }

    private void planCompleto() {
        cuenta(10, "1101", EstadoRegistro.ACTIVO);
        cuenta(20, "1402", EstadoRegistro.ACTIVO);
        cuenta(30, "2101", EstadoRegistro.ACTIVO);
        cuenta(50, "5104", EstadoRegistro.ACTIVO);
    }

    @Test
    void traduceCadaCodigoAlIdDeSuCuenta() {
        planCompleto();

        assertThat(configuracion.cuentas()).isEqualTo(new Cuentas(10, 20, 30, 50, 50));
    }

    @Test
    void usaLosCodigosConfiguradosYNoLosPredeterminados() {
        planCompleto();
        cuenta(60, "5105", EstadoRegistro.ACTIVO);
        ConfiguracionCredito propia = new ConfiguracionCredito(plan, "1101", "1402", "2101", "5104", "5105");

        Cuentas cuentas = propia.cuentas();

        assertThat(cuentas.intereses()).isEqualTo(50);
        assertThat(cuentas.mora()).isEqualTo(60);
    }

    @Test
    void unaCuentaQueNoExisteImpideContabilizar() {
        planCompleto();
        when(plan.findByCodigo("1402")).thenReturn(Optional.empty());

        assertThatThrownBy(configuracion::cuentas)
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("Falta el mapeo contable de créditos: la cuenta 1402 no existe o está inactiva en el plan de cuentas");
    }

    @Test
    void unaCuentaInactivaTampocoSeUsa() {
        planCompleto();
        cuenta(30, "2101", EstadoRegistro.INACTIVO);

        assertThatThrownBy(configuracion::cuentas)
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("la cuenta 2101 no existe o está inactiva");
    }
}
