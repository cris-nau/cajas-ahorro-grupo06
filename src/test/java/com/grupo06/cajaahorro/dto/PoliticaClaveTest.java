package com.grupo06.cajaahorro.dto;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.grupo06.cajaahorro.dto.validacion.PoliticaClave;

/** RNF-SEG-01: al menos 8 caracteres con letras y números. */
class PoliticaClaveTest {

    @ParameterizedTest
    @ValueSource(strings = { "Admin2026", "abc12345", "Clave-Segura_9", "12345678a" })
    void aceptaClavesValidas(String clave) {
        assertThat(clave).matches(PoliticaClave.PATRON);
    }

    @ParameterizedTest
    @ValueSource(strings = { "Abc1234", "abcdefgh", "12345678", "con espacio 1", "" })
    void rechazaClavesDebiles(String clave) {
        assertThat(clave).doesNotMatch(PoliticaClave.PATRON);
    }
}
