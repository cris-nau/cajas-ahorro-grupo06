package com.grupo06.cajaahorro.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.grupo06.cajaahorro.model.CodigoParametro;
import com.grupo06.cajaahorro.model.Naturaleza;

/**
 * Los datos de ejemplo se insertan directo en la base, sin pasar por los servicios.
 * Esta prueba comprueba que igual cumplen las reglas de RF-003, RF-004 y RF-007.
 */
class DatosDemoTest {

    @Test
    void elPlanDeCuentasRespetaLaJerarquiaCucSeps() {
        Map<String, DatosDemo.Cuenta> creadas = new HashMap<>();
        for (DatosDemo.Cuenta c : DatosDemo.PLAN_CUENTAS) {
            assertThat(creadas).as("código duplicado %s", c.codigo()).doesNotContainKey(c.codigo());
            if (c.codigoPadre() == null) {
                assertThat(c.codigo()).hasSize(1);
                assertThat(c.naturaleza().getDigitoCuc()).isEqualTo(c.codigo().charAt(0));
            } else {
                DatosDemo.Cuenta padre = creadas.get(c.codigoPadre());
                assertThat(padre).as("el padre de %s debe crearse antes", c.codigo()).isNotNull();
                assertThat(c.codigo()).startsWith(padre.codigo()).hasSizeGreaterThan(padre.codigo().length());
                assertThat(c.naturaleza()).isEqualTo(padre.naturaleza());
            }
            if (c.contrapartida() != null) {
                assertThat(creadas).as("la contrapartida de %s debe crearse antes", c.codigo())
                        .containsKey(c.contrapartida());
            }
            creadas.put(c.codigo(), c);
        }
    }

    @Test
    void hayUnValorValidoParaCadaParametro() {
        assertThat(DatosDemo.PARAMETROS).extracting(DatosDemo.Valor::codigo)
                .containsExactlyInAnyOrder(CodigoParametro.values());
        DatosDemo.PARAMETROS.forEach(v -> assertThat(v.codigo().validar(v.valor())).as(v.codigo().name()).isNull());
    }

    @Test
    void losTiposDeAportacionUsanCuentasValidas() {
        Set<String> padres = new java.util.HashSet<>();
        DatosDemo.PLAN_CUENTAS.forEach(c -> { if (c.codigoPadre() != null) padres.add(c.codigoPadre()); });
        DatosDemo.TIPOS_APORTACION.forEach(t -> {
            DatosDemo.Cuenta cuenta = DatosDemo.PLAN_CUENTAS.stream()
                    .filter(c -> c.codigo().equals(t.codigoCuenta())).findFirst().orElseThrow();
            assertThat(padres).as("%s debe ser de último nivel", cuenta.codigo()).doesNotContain(cuenta.codigo());
            assertThat(cuenta.naturaleza()).isIn(Naturaleza.PATRIMONIO, Naturaleza.INGRESO);
            assertThat(cuenta.contrapartida()).as("contrapartida de %s", cuenta.codigo()).isNotNull();
            if (t.fijo()) {
                assertThat(t.monto().signum()).isPositive();
            }
        });
    }

    @Test
    void losUsuariosDePruebaCubrenTodosLosPerfilesBase() {
        assertThat(PerfilesBase.TODOS).extracting(PerfilesBase.Definicion::nombre)
                .containsExactlyInAnyOrder(Arrays.stream(new String[] { PerfilesBase.ADMINISTRADOR,
                        PerfilesBase.CAJERO, PerfilesBase.COMITE_CREDITO, PerfilesBase.CONTADOR,
                        PerfilesBase.GERENCIA }).toArray(String[]::new));
    }
}
