package com.grupo06.cajaahorro.service;

import java.math.BigDecimal;

/** RF-011. Comprobación de la autorización de liquidación en la transacción del retiro. */
public interface LiquidacionAutorizada {

    /** Solo lectura. El resumen no debe consumir autorizaciones. El monto llega a dos decimales. */
    boolean verificar(Integer operador, Integer cuenta, Integer tipoAportacion, BigDecimal monto);
}
