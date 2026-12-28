package com.grupo06.cajaahorro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.grupo06.cajaahorro.exception.AutenticacionException;
import com.grupo06.cajaahorro.model.BitacoraAuditoria;
import com.grupo06.cajaahorro.repository.BitacoraAuditoriaRepository;

import tools.jackson.databind.json.JsonMapper;

/** RNF-SEG-03: la bitácora guarda quién, cuándo, qué y los valores previo y nuevo. Usa un JsonMapper real. */
@ExtendWith(MockitoExtension.class)
class BitacoraServiceTest {

    @Mock
    private BitacoraAuditoriaRepository repositorio;
    @Mock
    private UsuarioActual usuarioActual;

    private BitacoraService servicio;

    /** Valor de ejemplo con un decimal, para ver cómo queda en el JSON. */
    record Limite(String codigo, BigDecimal valor) {}

    @BeforeEach
    void crearServicio() {
        servicio = new BitacoraService(repositorio, usuarioActual, JsonMapper.builder().build());
    }

    private BitacoraAuditoria guardado() {
        ArgumentCaptor<BitacoraAuditoria> captor = ArgumentCaptor.forClass(BitacoraAuditoria.class);
        verify(repositorio).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void registraLaAccionAlNombreDelUsuarioDeLaSesion() {
        when(usuarioActual.id()).thenReturn(7);
        LocalDateTime antes = LocalDateTime.now();

        servicio.registrar("CONFIGURACION", "CREAR_PERFIL", "Perfil", 3, null, "CAJERO");

        BitacoraAuditoria b = guardado();
        assertThat(b.getIdUsuario()).isEqualTo(7);
        assertThat(b.getModulo()).isEqualTo("CONFIGURACION");
        assertThat(b.getAccion()).isEqualTo("CREAR_PERFIL");
        assertThat(b.getEntidadAfectada()).isEqualTo("Perfil");
        assertThat(b.getIdRegistroAfectado()).isEqualTo(3L);
        assertThat(b.getFechaHora()).isBetween(antes, LocalDateTime.now());
    }

    @Test
    void sinSesionNoRegistraNada() {
        when(usuarioActual.id()).thenThrow(
                new AutenticacionException(HttpStatus.UNAUTHORIZED, "Debe iniciar sesión para realizar esta acción"));

        assertThatThrownBy(() -> servicio.registrar("CONFIGURACION", "CREAR_PERFIL", "Perfil", 3, null, null))
                .isInstanceOf(AutenticacionException.class)
                .extracting("estado").isEqualTo(HttpStatus.UNAUTHORIZED);
        verify(repositorio, never()).save(any());
    }

    @Test
    void registrarComoUsaElUsuarioIndicadoSinConsultarLaSesion() {
        servicio.registrarComo(9, "SEGURIDAD", "BLOQUEO_USUARIO", "Usuario", 9, null, null);

        BitacoraAuditoria b = guardado();
        assertThat(b.getIdUsuario()).isEqualTo(9);
        assertThat(b.getAccion()).isEqualTo("BLOQUEO_USUARIO");
        verifyNoInteractions(usuarioActual);
    }

    @Test
    void aceptaRegistrosSinIdNiValores() {
        servicio.registrarComo(null, "SEGURIDAD", "LOGIN_FALLIDO", "Usuario", null, null, null);

        BitacoraAuditoria b = guardado();
        assertThat(b.getIdUsuario()).isNull();
        assertThat(b.getIdRegistroAfectado()).isNull();
        assertThat(b.getValorPrevio()).isNull();
        assertThat(b.getValorNuevo()).isNull();
    }

    @Test
    void convierteCualquierIdNumericoALong() {
        servicio.registrarComo(1, "CONTABILIDAD", "CREAR_ASIENTO", "AsientoContable", 9_000_000_000L, null, null);

        assertThat(guardado().getIdRegistroAfectado()).isEqualTo(9_000_000_000L);
    }

    @Test
    void guardaUnTextoTalCualSinComillasJson() {
        servicio.registrarComo(1, "CONFIGURACION", "ESTADO_USUARIO", "Usuario", 5, "ACTIVO", "BLOQUEADO");

        BitacoraAuditoria b = guardado();
        assertThat(b.getValorPrevio()).isEqualTo("ACTIVO");
        assertThat(b.getValorNuevo()).isEqualTo("BLOQUEADO");
    }

    @Test
    void serializaLosObjetosComoJson() {
        servicio.registrarComo(1, "CONFIGURACION", "EDITAR_PARAMETRO", "Parametro", 2,
                new Limite("LIMITE_DIARIO_RETIRO", new BigDecimal("300.00")),
                new Limite("LIMITE_DIARIO_RETIRO", new BigDecimal("450.50")));

        BitacoraAuditoria b = guardado();
        assertThat(b.getValorPrevio()).isEqualTo("{\"codigo\":\"LIMITE_DIARIO_RETIRO\",\"valor\":300.00}");
        assertThat(b.getValorNuevo()).isEqualTo("{\"codigo\":\"LIMITE_DIARIO_RETIRO\",\"valor\":450.50}");
    }
}
