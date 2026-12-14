package com.grupo06.cajaahorro.model;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.grupo06.cajaahorro.exception.ReglaNegocioException;

/**
 * RF-015: tabla de amortización por el método francés (cuota fija). Usa BigDecimal y redondeo medio
 * hacia arriba al centavo (RD-01, AD-07). La última cuota toma todo el capital restante, así que la
 * suma del capital es igual al monto aprobado y el saldo final es exactamente USD 0.00.
 *
 * El método francés es la propuesta del equipo: el Anexo C de la SRS deja pendiente confirmar
 * francés o alemán con el reglamento de la caja.
 */
public final class TablaAmortizacion {

    public static final int MAX_CUOTAS = 360;
    private static final MathContext MC = MathContext.DECIMAL128;
    private static final BigDecimal CIEN = new BigDecimal("100");

    public record Fila(int numero, LocalDate vencimiento, BigDecimal capital, BigDecimal interes,
                       BigDecimal total, BigDecimal saldo) {}

    private TablaAmortizacion() {
    }

    public static List<Fila> frances(BigDecimal monto, BigDecimal tasaAnual, int cuotas,
                                     FrecuenciaPago frecuencia, LocalDate fechaBase) {
        if (monto == null || monto.signum() <= 0 || monto.stripTrailingZeros().scale() > 2) {
            throw new ReglaNegocioException("El monto debe ser positivo y con hasta 2 decimales", "monto");
        }
        if (tasaAnual == null || tasaAnual.signum() < 0 || tasaAnual.compareTo(CIEN) > 0) {
            throw new ReglaNegocioException("La tasa anual debe estar entre 0 y 100 %", "tasa");
        }
        if (cuotas < 1 || cuotas > MAX_CUOTAS) {
            throw new ReglaNegocioException("El número de cuotas debe estar entre 1 y " + MAX_CUOTAS, "numeroCuotas");
        }
        BigDecimal i = tasaPeriodo(tasaAnual, frecuencia);
        BigDecimal base = monto.setScale(2, RoundingMode.HALF_UP);
        List<Fila> filas = construir(base, i, cuotas, frecuencia, fechaBase, false);
        if (filas == null) {
            // Con plazos muy largos, el centavo redondeado de la cuota fija se acumula y saldaría el
            // crédito antes de tiempo. En ese caso la cuota se recalcula con el saldo pendiente.
            filas = construir(base, i, cuotas, frecuencia, fechaBase, true);
        }
        if (filas == null) {
            throw new ReglaNegocioException(
                    "El monto, la tasa y el número de cuotas no permiten amortizar capital en cada cuota",
                    "numeroCuotas");
        }
        return filas;
    }

    /** Devuelve null si alguna cuota anterior a la última quedaría sin capital o saldaría el crédito. */
    private static List<Fila> construir(BigDecimal monto, BigDecimal i, int cuotas, FrecuenciaPago frecuencia,
                                        LocalDate fechaBase, boolean recalcular) {
        List<Fila> filas = new ArrayList<>(cuotas);
        BigDecimal saldo = monto;
        BigDecimal cuota = cuotaFija(monto, i, cuotas);
        for (int n = 1; n <= cuotas; n++) {
            if (recalcular) {
                cuota = cuotaFija(saldo, i, cuotas - n + 1);
            }
            BigDecimal interes = centavos(saldo.multiply(i, MC));
            BigDecimal capital = n == cuotas ? saldo : cuota.subtract(interes);
            if (capital.signum() <= 0 || (n < cuotas && capital.compareTo(saldo) >= 0)) {
                return null;
            }
            saldo = saldo.subtract(capital);
            filas.add(new Fila(n, frecuencia.vencimiento(fechaBase, n), capital, interes,
                    capital.add(interes), saldo));
        }
        return filas;
    }

    /** Tasa del período = tasa anual / 100 / períodos por año. */
    public static BigDecimal tasaPeriodo(BigDecimal tasaAnual, FrecuenciaPago frecuencia) {
        return tasaAnual.divide(CIEN, MC).divide(BigDecimal.valueOf(frecuencia.getPeriodosPorAnio()), MC);
    }

    /** Cuota = P · i / (1 − (1 + i)^−n). Con tasa 0 es P / n. */
    static BigDecimal cuotaFija(BigDecimal monto, BigDecimal i, int n) {
        if (i.signum() == 0) {
            return monto.divide(BigDecimal.valueOf(n), 2, RoundingMode.HALF_UP);
        }
        BigDecimal factor = BigDecimal.ONE.add(i).pow(n, MC);
        BigDecimal cuota = monto.multiply(i, MC).multiply(factor, MC)
                .divide(factor.subtract(BigDecimal.ONE), MC);
        return centavos(cuota);
    }

    static BigDecimal centavos(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP);
    }
}
