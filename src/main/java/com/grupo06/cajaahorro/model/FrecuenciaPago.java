package com.grupo06.cajaahorro.model;

import java.time.LocalDate;

/**
 * Frecuencia de las cuotas (RF-013). Cada una define cuántos períodos tiene un año, para convertir
 * la tasa anual en tasa del período, y cómo se calcula el vencimiento de la cuota n.
 */
public enum FrecuenciaPago {
    MENSUAL(12),
    QUINCENAL(24),
    SEMANAL(52);

    private final int periodosPorAnio;

    FrecuenciaPago(int periodosPorAnio) {
        this.periodosPorAnio = periodosPorAnio;
    }

    public int getPeriodosPorAnio() {
        return periodosPorAnio;
    }

    /** Fecha de vencimiento de la cuota número n contada desde la fecha base. */
    public LocalDate vencimiento(LocalDate base, int n) {
        return switch (this) {
            case MENSUAL -> base.plusMonths(n);
            case QUINCENAL -> base.plusDays(15L * n);
            case SEMANAL -> base.plusWeeks(n);
        };
    }

    /** Plazo en meses (redondeado hacia arriba) para compararlo con PLAZO_MAXIMO_CREDITO. */
    public int mesesEquivalentes(int cuotas) {
        return (int) Math.ceil(cuotas * 12.0 / periodosPorAnio);
    }
}
