package com.grupo06.cajaahorro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.grupo06.cajaahorro.dto.CredencialSocioResponse;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.EstadoSocio;
import com.grupo06.cajaahorro.model.Socio;
import com.grupo06.cajaahorro.repository.SocioRepository;
import com.grupo06.cajaahorro.service.TokenService.TokenEmitido;

/** RF-012 y RNF-SEG-05: ventanilla emite la credencial con la que el socio consulta su saldo. */
@ExtendWith(MockitoExtension.class)
class CredencialSocioServiceTest {

    private static final String TOKEN = "eyJ.token-del-socio.firma";
    private static final Instant VENCE = Instant.parse("2027-01-27T15:00:00Z");

    @Mock
    private SocioRepository socios;
    @Mock
    private TokenService tokens;
    @Mock
    private BitacoraService bitacora;

    private CredencialSocioService servicio;

    @BeforeEach
    void crearServicio() {
        servicio = new CredencialSocioService(socios, tokens, bitacora);
    }

    private static Socio socio(EstadoSocio estado) {
        Socio s = new Socio();
        s.setIdSocio(42);
        s.setCedula("1710034065");
        s.setEstado(estado);
        return s;
    }

    @Test
    void emiteLaCredencialDeUnSocioActivo() {
        Socio ana = socio(EstadoSocio.ACTIVO);
        when(socios.findById(42)).thenReturn(Optional.of(ana));
        when(tokens.emitirSocio(ana)).thenReturn(new TokenEmitido(TOKEN, VENCE));

        CredencialSocioResponse r = servicio.emitir(42);

        assertThat(r).isEqualTo(new CredencialSocioResponse(42, "1710034065", TOKEN, VENCE));
    }

    @Test
    void laBitacoraRegistraLaEmisionPeroNoElToken() {
        Socio ana = socio(EstadoSocio.ACTIVO);
        when(socios.findById(42)).thenReturn(Optional.of(ana));
        when(tokens.emitirSocio(ana)).thenReturn(new TokenEmitido(TOKEN, VENCE));

        servicio.emitir(42);

        ArgumentCaptor<Object> nuevo = ArgumentCaptor.forClass(Object.class);
        verify(bitacora).registrar(eq("SOCIOS"), eq("EMITIR_CREDENCIAL_CONSULTA"), eq("Socio"), eq(42), eq(null),
                nuevo.capture());
        // Quien lea la bitácora no debe poder usar la credencial.
        assertThat(nuevo.getValue()).isEqualTo(Map.of("expiraEn", "2027-01-27T15:00:00Z"));
        assertThat(nuevo.getValue().toString()).doesNotContain(TOKEN);
    }

    @Test
    void noEmiteCredencialAUnSocioInactivo() {
        when(socios.findById(42)).thenReturn(Optional.of(socio(EstadoSocio.INACTIVO)));

        assertThatThrownBy(() -> servicio.emitir(42))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("Solo un socio activo puede recibir una credencial de consulta");
        verifyNoInteractions(tokens, bitacora);
    }

    @Test
    void unSocioInexistenteResponde404() {
        when(socios.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.emitir(99))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessage("No existe el socio con id 99");
        verifyNoInteractions(tokens, bitacora);
    }
}
