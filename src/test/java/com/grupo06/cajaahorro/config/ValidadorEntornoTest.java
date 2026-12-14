package com.grupo06.cajaahorro.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** Hallazgo 1: no se puede desplegar en producción con las credenciales públicas del repositorio. */
class ValidadorEntornoTest {

    private static final String SECRETO_DEV = "clave-de-desarrollo-grupo06-cambiar-en-produccion";
    private static final String SECRETO_REAL = "q8Zr2vNw5LxT9bKc3HmPy7DsFj4GaE1u";

    @Test
    void enProduccionNoArrancaConElSecretoDeDesarrollo() {
        ValidadorEntorno v = new ValidadorEntorno(produccion(), SECRETO_DEV, "", false);
        assertThatThrownBy(v::afterPropertiesSet).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRETO");
    }

    @Test
    void enProduccionNoArrancaConLaClaveDeEjemploNiConDatosDemo() {
        ValidadorEntorno v = new ValidadorEntorno(produccion(), SECRETO_REAL, "Admin2026", true);
        assertThatThrownBy(v::afterPropertiesSet)
                .hasMessageContaining("ADMIN_CLAVE").hasMessageContaining("DATOS_DEMO");
    }

    @Test
    void enProduccionRechazaUnaClaveInicialDebil() {
        assertThat(new ValidadorEntorno(produccion(), SECRETO_REAL, "corta", false).problemas())
                .anyMatch(p -> p.contains("política"));
    }

    @Test
    void enProduccionConCredencialesPropiasArranca() {
        assertThatCode(new ValidadorEntorno(produccion(), SECRETO_REAL, "OtraClave2027", false)::afterPropertiesSet)
                .doesNotThrowAnyException();
    }

    @Test
    void enDesarrolloSoloAvisa() {
        assertThatCode(new ValidadorEntorno(new MockEnvironment(), SECRETO_DEV, "Admin2026", true)::afterPropertiesSet)
                .doesNotThrowAnyException();
    }

    private MockEnvironment produccion() {
        MockEnvironment e = new MockEnvironment();
        e.setActiveProfiles(ValidadorEntorno.PERFIL_PRODUCCION);
        return e;
    }
}
