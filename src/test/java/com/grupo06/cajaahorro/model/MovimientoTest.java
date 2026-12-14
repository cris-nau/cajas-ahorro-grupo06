package com.grupo06.cajaahorro.model;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.grupo06.cajaahorro.exception.ReglaNegocioException;

import static com.grupo06.cajaahorro.model.TipoMovimiento.*;
import static org.assertj.core.api.Assertions.*;

class MovimientoTest {

    private Cuenta cuenta(String saldo, String pignorado) {
        var cuenta = new Cuenta();
        cuenta.setSaldo(new BigDecimal(saldo));
        cuenta.setSaldoPignorado(new BigDecimal(pignorado));
        return cuenta;
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "0", "1.001", "2.000", "10000000000", "1E+10"})
    void rechazaMontoInvalido(String valor) {
        assertThatThrownBy(() -> Movimiento.calcularSaldo(cuenta("0", "0"), DEPOSITO, new BigDecimal(valor)))
                .isInstanceOf(ReglaNegocioException.class);
    }

    @Test
    void respetaCentavosPignoracionYCapacidadDecimal() {
        var cuenta = cuenta("500.51", "100.02");
        assertThat(Movimiento.calcularSaldo(cuenta, RETIRO, new BigDecimal("400.49"))).isEqualByComparingTo("100.02");
        assertThatThrownBy(() -> Movimiento.calcularSaldo(cuenta, RETIRO, new BigDecimal("400.50")))
                .isInstanceOf(ReglaNegocioException.class);
        assertThat(Movimiento.calcularSaldo(cuenta, DEPOSITO, new BigDecimal("0.01"))).isEqualByComparingTo("500.52");
        assertThat(cuenta.getSaldo()).isEqualByComparingTo("500.51");
        assertThatThrownBy(() -> Movimiento.calcularSaldo(cuenta, DEPOSITO, new BigDecimal("9999999999.99")))
                .isInstanceOf(ReglaNegocioException.class);
    }
}
