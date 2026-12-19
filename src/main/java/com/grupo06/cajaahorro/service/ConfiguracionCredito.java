package com.grupo06.cajaahorro.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.PlanCuentas;
import com.grupo06.cajaahorro.repository.PlanCuentasRepository;

/**
 * Mapeo contable de créditos (RF-003, RF-018). Las cuentas se identifican por su código del plan
 * de cuentas (CUC-SEPS) en application.properties, nunca las elige el cliente. Si una cuenta no
 * existe o está inactiva, la operación responde 409 y no se contabiliza nada.
 */
@Component
public class ConfiguracionCredito {

    public record Cuentas(Integer caja, Integer cartera, Integer ahorros, Integer intereses, Integer mora) {}

    private final PlanCuentasRepository plan;
    private final String caja;
    private final String cartera;
    private final String ahorros;
    private final String intereses;
    private final String mora;

    public ConfiguracionCredito(PlanCuentasRepository plan,
                                @Value("${app.contable.cuenta-caja:1101}") String caja,
                                @Value("${app.contable.cuenta-cartera:1402}") String cartera,
                                @Value("${app.contable.cuenta-ahorros:2101}") String ahorros,
                                @Value("${app.contable.cuenta-intereses-credito:5104}") String intereses,
                                @Value("${app.contable.cuenta-mora-credito:5104}") String mora) {
        this.plan = plan;
        this.caja = caja;
        this.cartera = cartera;
        this.ahorros = ahorros;
        this.intereses = intereses;
        this.mora = mora;
    }

    public Cuentas cuentas() {
        return new Cuentas(id(caja), id(cartera), id(ahorros), id(intereses), id(mora));
    }

    private Integer id(String codigo) {
        return plan.findByCodigo(codigo)
                .filter(c -> c.getEstado() == EstadoRegistro.ACTIVO)
                .map(PlanCuentas::getIdCuentaContable)
                .orElseThrow(() -> new ReglaNegocioException("Falta el mapeo contable de créditos: la cuenta "
                        + codigo + " no existe o está inactiva en el plan de cuentas"));
    }
}
