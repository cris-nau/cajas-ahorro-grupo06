package com.grupo06.cajaahorro.config;

import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.grupo06.cajaahorro.model.CodigoParametro;
import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.PlanCuentas;
import com.grupo06.cajaahorro.model.TipoCuenta;
import com.grupo06.cajaahorro.model.TipoMovimiento;
import com.grupo06.cajaahorro.repository.PlanCuentasRepository;
import com.grupo06.cajaahorro.service.ConfiguracionMovimiento;

/**
 * Cuentas contables de depósitos y retiros (RF-003, RF-007), tomadas del plan de cuentas:
 * <ul>
 * <li>Ahorros: la cuenta {@code app.contable.cuenta-ahorros} (2101 Depósitos a la vista).</li>
 * <li>Aportaciones: la cuenta del tipo de aportación.</li>
 * </ul>
 * El otro lado del asiento es siempre la contrapartida de esa cuenta. Depósito: Debe contrapartida (Caja),
 * Haber cuenta. Retiro: al revés. Si falta algo o está inactivo no se inventa un valor: se devuelve vacío
 * y el servicio de movimientos responde 409.
 */
@Component
public class ConfiguracionMovimientoPlanCuentas implements ConfiguracionMovimiento {

    private final PlanCuentasRepository planCuentas;
    private final String codigoAhorros;

    public ConfiguracionMovimientoPlanCuentas(PlanCuentasRepository planCuentas,
            @Value("${app.contable.cuenta-ahorros:2101}") String codigoAhorros) {
        this.planCuentas = planCuentas;
        this.codigoAhorros = codigoAhorros;
    }

    @Override
    public Optional<Cuentas> cuentas(TipoCuenta tipo, TipoMovimiento movimiento, Integer cuentaAportacion) {
        if (tipo == null || movimiento == null) {
            return Optional.empty();
        }
        Optional<PlanCuentas> cuenta = tipo == TipoCuenta.AHORRO_VISTA
                ? planCuentas.findByCodigo(codigoAhorros)
                : Optional.ofNullable(cuentaAportacion).flatMap(planCuentas::findById);
        return cuenta
                .filter(c -> c.getEstado() == EstadoRegistro.ACTIVO)
                .filter(c -> c.getContrapartida() != null
                        && c.getContrapartida().getEstado() == EstadoRegistro.ACTIVO)
                .map(c -> {
                    Integer propia = c.getIdCuentaContable();
                    Integer contrapartida = c.getContrapartida().getIdCuentaContable();
                    return movimiento == TipoMovimiento.DEPOSITO
                            ? new Cuentas(contrapartida, propia)
                            : new Cuentas(propia, contrapartida);
                });
    }

    @Override
    public String codigoLimiteDiario() {
        return CodigoParametro.LIMITE_DIARIO_RETIRO.name();
    }
}
