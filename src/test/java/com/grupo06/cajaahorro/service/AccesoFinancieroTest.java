package com.grupo06.cajaahorro.service;

import java.util.Optional;
import java.util.Set;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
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

    private static AccesoFinanciero con(SeguridadFinanciera.Identidad identidad) {
        return new AccesoFinanciero(Optional.of(() -> Optional.of(identidad)));
    }

    private static void denegado(ThrowingCallable llamada) {
        assertThatThrownBy(llamada).isInstanceOf(AccesoFinancieroException.class)
                .hasMessage("Acceso denegado")
                .extracting("estado").isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void sinCredencialVigenteResponde401() {
        var acceso = new AccesoFinanciero(Optional.of(Optional::empty));

        assertThatThrownBy(() -> acceso.exigir(AccionFinanciera.DEPOSITAR_AHORRO))
                .isInstanceOf(AccesoFinancieroException.class)
                .hasMessage("Se requiere una credencial vigente")
                .extracting("estado").isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void elOperadorConPermisoQuedaIdentificado() {
        var acceso = con(new SeguridadFinanciera.Identidad(7, null, null, Set.of(AccionFinanciera.DEPOSITAR_AHORRO)));

        assertThat(acceso.exigir(AccionFinanciera.DEPOSITAR_AHORRO)).isEqualTo(7);
        denegado(() -> acceso.exigir(AccionFinanciera.REVERSAR_ASIENTO));
    }

    @Test
    void unIdDeOperadorNoValidoSeDeniega() {
        var accion = AccionFinanciera.DEPOSITAR_AHORRO;

        denegado(() -> con(new SeguridadFinanciera.Identidad(0, null, null, Set.of(accion))).exigir(accion));
        denegado(() -> con(new SeguridadFinanciera.Identidad(-3, null, null, Set.of(accion))).exigir(accion));
    }

    @Test
    void elTitularSoloConsultaConSuPropiaCedula() {
        var acceso = con(new SeguridadFinanciera.Identidad(null, 42, "1710034065", Set.of(AccionFinanciera.CONSULTAR_SALDO)));

        assertThat(acceso.exigirTitular("1710034065")).isEqualTo(42);
        denegado(() -> acceso.exigirTitular("0100000009"));
        denegado(() -> acceso.exigirTitular(null));
    }

    @Test
    void laConsultaDelTitularExigeUnSocioYElPermiso() {
        // Un usuario interno no tiene id de socio, aunque tuviera el permiso.
        denegado(() -> con(new SeguridadFinanciera.Identidad(7, null, "1710034065",
                Set.of(AccionFinanciera.CONSULTAR_SALDO))).exigirTitular("1710034065"));
        denegado(() -> con(new SeguridadFinanciera.Identidad(null, 0, "1710034065",
                Set.of(AccionFinanciera.CONSULTAR_SALDO))).exigirTitular("1710034065"));
        denegado(() -> con(new SeguridadFinanciera.Identidad(null, 42, "1710034065",
                Set.of(AccionFinanciera.DEPOSITAR_AHORRO))).exigirTitular("1710034065"));
    }
}
