package com.grupo06.cajaahorro.model;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * RF-017: interés de mora sobre el capital de la cuota vencida, con la tasa de mora anual vigente
 * (TASA_MORA, RF-004) y año comercial de 360 días. Redondeo medio hacia arriba al centavo (RD-01).
 * La base de 360 días es una propuesta del equipo pendiente de confirmar con el reglamento.
 */
public final class CalculoMora {

    private static final BigDecimal BASE = new BigDecimal("36000"); // 360 días × 100 %

    private CalculoMora() {
    }

    /** Días entre el vencimiento y la fecha de pago; 0 si se paga a tiempo. */
    public static int diasMora(LocalDate vencimiento, LocalDate fechaPago) {
        long dias = ChronoUnit.DAYS.between(vencimiento, fechaPago);
        return (int) Math.max(0, Math.min(dias, Short.MAX_VALUE));
    }

    public static BigDecimal valor(BigDecimal capital, BigDecimal tasaMoraAnual, int dias) {
        if (dias <= 0 || capital.signum() <= 0 || tasaMoraAnual.signum() <= 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        return capital.multiply(tasaMoraAnual).multiply(BigDecimal.valueOf(dias))
                .divide(BASE, MathContext.DECIMAL128).setScale(2, RoundingMode.HALF_UP);
    }
}
