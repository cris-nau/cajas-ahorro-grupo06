package com.grupo06.cajaahorro.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

import com.grupo06.cajaahorro.exception.ReglaNegocioException;

/** RF-015 y RD-01: en tablas de 12, 60 y 120 cuotas el capital suma el monto y el saldo final es 0.00. */
class TablaAmortizacionTest {

    private static final LocalDate BASE = LocalDate.of(2026, 1, 31);

    @ParameterizedTest
    @CsvSource({
            "5000.00, 15, 12, MENSUAL", "5000.00, 15, 60, MENSUAL", "5000.00, 15, 120, MENSUAL",
            "1234.56, 12.5, 12, QUINCENAL", "99999.99, 18, 120, SEMANAL", "800.00, 0, 12, MENSUAL",
            "1000.00, 15.5, 360, MENSUAL"})
    void capitalSumaElMontoYSaldoFinalEsCero(BigDecimal monto, BigDecimal tasa, int cuotas, FrecuenciaPago f) {
        List<TablaAmortizacion.Fila> tabla = TablaAmortizacion.frances(monto, tasa, cuotas, f, BASE);

        assertThat(tabla).hasSize(cuotas);
        assertThat(tabla.stream().map(TablaAmortizacion.Fila::capital).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo(monto);
        assertThat(tabla.get(cuotas - 1).saldo()).isEqualByComparingTo("0.00");
        assertThat(tabla).allSatisfy(fila -> {
            assertThat(fila.total()).isEqualByComparingTo(fila.capital().add(fila.interes()));
            assertThat(fila.capital().signum()).isPositive();
            assertThat(fila.capital().scale()).isEqualTo(2);
        });
    }

    @Test
    void cuotaFijaConRedondeoMedioHaciaArribaYUltimaAjustada() {
        var tabla = TablaAmortizacion.frances(new BigDecimal("1000.00"), new BigDecimal("12"), 12,
                FrecuenciaPago.MENSUAL, BASE);

        assertThat(tabla.get(0).interes()).isEqualByComparingTo("10.00");
        assertThat(tabla.get(0).total()).isEqualByComparingTo("88.85");
        assertThat(tabla.subList(0, 11)).allSatisfy(f -> assertThat(f.total()).isEqualByComparingTo("88.85"));
        assertThat(tabla.get(11).total()).isEqualByComparingTo("88.84");
    }

    @Test
    void vencimientosSeCuentanDesdeLaFechaBaseSinArrastrarFinDeMes() {
        var tabla = TablaAmortizacion.frances(new BigDecimal("300"), new BigDecimal("12"), 3,
                FrecuenciaPago.MENSUAL, BASE);

        assertThat(tabla).extracting(TablaAmortizacion.Fila::vencimiento).containsExactly(
                LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31), LocalDate.of(2026, 4, 30));
    }

    @Test
    void rechazaDatosInvalidos() {
        assertThatThrownBy(() -> TablaAmortizacion.frances(new BigDecimal("0"), BigDecimal.TEN, 12,
                FrecuenciaPago.MENSUAL, BASE)).isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> TablaAmortizacion.frances(new BigDecimal("100.001"), BigDecimal.TEN, 12,
                FrecuenciaPago.MENSUAL, BASE)).isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> TablaAmortizacion.frances(new BigDecimal("100"), BigDecimal.TEN, 0,
                FrecuenciaPago.MENSUAL, BASE)).isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> TablaAmortizacion.frances(new BigDecimal("0.01"), BigDecimal.TEN, 12,
                FrecuenciaPago.MENSUAL, BASE)).hasMessageContaining("no permiten amortizar");
    }

    @Test
    void moraSobreCapitalConAnioDe360Dias() {
        assertThat(CalculoMora.diasMora(LocalDate.of(2026, 1, 10), LocalDate.of(2026, 2, 9))).isEqualTo(30);
        assertThat(CalculoMora.diasMora(LocalDate.of(2026, 1, 10), LocalDate.of(2026, 1, 10))).isZero();
        assertThat(CalculoMora.valor(new BigDecimal("100.00"), new BigDecimal("3"), 30)).isEqualByComparingTo("0.25");
        assertThat(CalculoMora.valor(new BigDecimal("333.30"), new BigDecimal("3"), 5)).isEqualByComparingTo("0.14");
        assertThat(CalculoMora.valor(new BigDecimal("100.00"), new BigDecimal("3"), 0)).isEqualByComparingTo("0.00");
    }

    @Test
    void plazoEnMesesSegunFrecuencia() {
        assertThat(FrecuenciaPago.MENSUAL.mesesEquivalentes(36)).isEqualTo(36);
        assertThat(FrecuenciaPago.QUINCENAL.mesesEquivalentes(25)).isEqualTo(13);
        assertThat(FrecuenciaPago.SEMANAL.mesesEquivalentes(52)).isEqualTo(12);
    }
}
