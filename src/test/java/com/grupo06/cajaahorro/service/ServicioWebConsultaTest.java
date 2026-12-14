package com.grupo06.cajaahorro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpStatus;

import com.grupo06.cajaahorro.dto.ConsultaSaldoRequest;
import com.grupo06.cajaahorro.dto.ConsultaSaldoResponse;
import com.grupo06.cajaahorro.exception.AccesoFinancieroException;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.repository.ConsultaSaldoRepository;

class ServicioWebConsultaTest {

    private final AccesoFinanciero acceso = mock(AccesoFinanciero.class);
    private final ConsultaSaldoRepository consultas = mock(ConsultaSaldoRepository.class);
    private final ServicioWebConsulta servicio = new ServicioWebConsulta(acceso, consultas);
    private final ConsultaSaldoRequest req = new ConsultaSaldoRequest("0100000009", "AHO-TEST");

    @ParameterizedTest
    @EnumSource(value = HttpStatus.class, names = {"UNAUTHORIZED", "FORBIDDEN"})
    void noConsultaSaldosSinPermisoDelTitular(HttpStatus estado) {
        var denegado = new AccesoFinancieroException(estado, "Acceso denegado");
        when(acceso.exigirTitular(req.cedula())).thenThrow(denegado);
        assertThatThrownBy(() -> servicio.consultar(req)).isSameAs(denegado);
        verifyNoInteractions(consultas);
    }

    @Test
    void ocultaLosIdentificadoresCuandoLaCuentaNoPerteneceAlSocio() {
        when(acceso.exigirTitular(req.cedula())).thenReturn(22);
        when(consultas.consultar(22, req)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> servicio.consultar(req))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessage("Cuenta no disponible");
    }

    @Test
    void consultaConElSocioAutorizadoYAdmiteHistorialVacio() {
        when(acceso.exigirTitular(req.cedula())).thenReturn(22);
        var saldo = new ConsultaSaldoResponse(new BigDecimal("0.00"), List.of());
        when(consultas.consultar(22, req)).thenReturn(Optional.of(saldo));
        assertThat(servicio.consultar(req)).isEqualTo(saldo);
    }
}
