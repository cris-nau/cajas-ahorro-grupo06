package com.grupo06.cajaahorro.service;

import java.util.Optional;

import com.grupo06.cajaahorro.model.TipoCuenta;
import com.grupo06.cajaahorro.model.TipoMovimiento;

/** RF-003/004. El catálogo define ambos lados y el código del parámetro, nunca el cliente. */
public interface ConfiguracionMovimiento {

    record Cuentas(Integer debe, Integer haber) {}

    Optional<Cuentas> cuentas(TipoCuenta cuenta, TipoMovimiento movimiento, Integer cuentaContableAportacion);

    String codigoLimiteDiario();
}
