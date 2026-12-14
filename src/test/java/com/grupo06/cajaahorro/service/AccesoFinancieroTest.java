package com.grupo06.cajaahorro.service;

import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.grupo06.cajaahorro.exception.AccesoFinancieroException;

import static org.assertj.core.api.Assertions.*;

class AccesoFinancieroTest {

    @Test
    void sinAdaptadorTodasLasAccionesSeDeniegan() {
        var acceso = new AccesoFinanciero(Optional.empty());
        for (var accion : AccionFinanciera.values()) {
            assertThatThrownBy(() -> acceso.exigir(accion)).isInstanceOf(AccesoFinancieroException.class)
                    .extracting("estado").isEqualTo(HttpStatus.UNAUTHORIZED);
        }
        assertThatThrownBy(() -> acceso.exigirTitular("0100000009")).isInstanceOf(AccesoFinancieroException.class);
    }

    @Test
    void autorizacionNoSustituyeAlOperador() {
        var accion = AccionFinanciera.DEPOSITAR_AHORRO;
        var identidad = new SeguridadFinanciera.Identidad(null, 1, "0100000009", Set.of(accion));
        var acceso = new AccesoFinanciero(Optional.of(() -> Optional.of(identidad)));
        assertThatThrownBy(() -> acceso.exigir(accion)).isInstanceOf(AccesoFinancieroException.class)
                .extracting("estado").isEqualTo(HttpStatus.FORBIDDEN);
    }
}
