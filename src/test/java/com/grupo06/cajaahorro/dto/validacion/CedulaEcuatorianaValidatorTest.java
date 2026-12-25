package com.grupo06.cajaahorro.dto.validacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mockStatic;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

class CedulaEcuatorianaValidatorTest {

    private final CedulaEcuatorianaValidator validador = new CedulaEcuatorianaValidator();

    @ParameterizedTest
    @ValueSource(strings = { "1710034065", "0102030400", "3050000003" })
    void aceptaCedulasConDigitoVerificadorCorrecto(String cedula) {
        assertThat(CedulaEcuatorianaValidator.esValida(cedula)).isTrue();
    }

    @ParameterizedTest
    @CsvSource({
            "1710034064, dígito verificador incorrecto",
            "0010000008, provincia 00",
            "2510000009, provincia 25",
            "1760000008, tercer dígito igual a 6",
            "171003406, nueve dígitos",
            "17100340650, once dígitos",
            "17A0034065, contiene letras"
    })
    void rechazaCedulasInvalidas(String cedula, String motivo) {
        assertThat(CedulaEcuatorianaValidator.esValida(cedula)).as(motivo).isFalse();
    }

    @Test
    void dejaElValorNuloALaValidacionNotBlank() {
        assertThat(validador.isValid(null, null)).isTrue();
    }

    /** mockStatic de Mockito cubre el caso para el que se usaría PowerMock. */
    @Test
    void isValidDelegaEnElMetodoEstatico() {
        try (MockedStatic<CedulaEcuatorianaValidator> estatico = mockStatic(CedulaEcuatorianaValidator.class)) {
            estatico.when(() -> CedulaEcuatorianaValidator.esValida("cualquiera")).thenReturn(true);

            assertThat(validador.isValid("cualquiera", null)).isTrue();
            estatico.verify(() -> CedulaEcuatorianaValidator.esValida("cualquiera"));
        }
    }
}
