package com.grupo06.cajaahorro.controller;

import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.grupo06.cajaahorro.dto.ConsultaSaldoRequest;
import com.grupo06.cajaahorro.dto.ConsultaSaldoResponse;
import com.grupo06.cajaahorro.dto.ConsultaSaldoResponse.MovimientoResumido;
import com.grupo06.cajaahorro.exception.AccesoFinancieroException;
import com.grupo06.cajaahorro.exception.ManejadorGlobalErrores;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.model.TipoMovimiento;
import com.grupo06.cajaahorro.service.ServicioWebConsulta;

/** Contrato HTTP de RF-012. La credencial del socio se prueba en CanalSocioSeguridadTest. */
class ConsultaSaldoControllerTest {

    private static final String JSON_VALIDO = """
            {"cedula":"0100000009","numeroCuenta":"AHO-1"}
            """;
    private static final ConsultaSaldoRequest SOLICITUD = new ConsultaSaldoRequest("0100000009", "AHO-1");

    private final ServicioWebConsulta servicio = mock(ServicioWebConsulta.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ConsultaSaldoController(servicio))
            .setControllerAdvice(new ManejadorGlobalErrores()).build();

    @Test
    void devuelveElSaldoYLosMovimientosEnElOrdenDelServicio() throws Exception {
        when(servicio.consultar(SOLICITUD)).thenReturn(new ConsultaSaldoResponse(new BigDecimal("70.25"), List.of(
                new MovimientoResumido(LocalDateTime.of(2026, 12, 2, 10, 0), TipoMovimiento.RETIRO,
                        new BigDecimal("30.00"), new BigDecimal("70.25")),
                new MovimientoResumido(LocalDateTime.of(2026, 12, 1, 9, 0), TipoMovimiento.DEPOSITO,
                        new BigDecimal("100.25"), new BigDecimal("100.25")))));

        mvc.perform(post(ConsultaSaldoController.RUTA).contentType(APPLICATION_JSON).content(JSON_VALIDO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saldo").value(70.25))
                .andExpect(jsonPath("$.movimientos.length()").value(2))
                .andExpect(jsonPath("$.movimientos[0].tipo").value("RETIRO"))
                .andExpect(jsonPath("$.movimientos[0].monto").value(30.00))
                .andExpect(jsonPath("$.movimientos[1].tipo").value("DEPOSITO"));
    }

    @ParameterizedTest
    @CsvSource({"0100000009,010000000,cedula,La cédula debe tener diez dígitos",
            "0100000009,01000000A9,cedula,La cédula debe tener diez dígitos",
            "AHO-1,' ',numeroCuenta,El número de cuenta es obligatorio",
            "AHO-1,AHO-2026-0000000000001,numeroCuenta,El número de cuenta no puede exceder 20 caracteres"})
    void rechazaIdentificadoresInvalidosSinConsultar(String valido, String invalido, String campo, String mensaje)
            throws Exception {
        mvc.perform(post(ConsultaSaldoController.RUTA).contentType(APPLICATION_JSON)
                .content(JSON_VALIDO.replace(valido, invalido)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos." + campo).value(mensaje));
        verifyNoInteractions(servicio);
    }

    @ParameterizedTest
    @EnumSource(value = HttpStatus.class, names = {"UNAUTHORIZED", "FORBIDDEN"})
    void conservaElEstadoDeUnAccesoDenegado(HttpStatus estado) throws Exception {
        when(servicio.consultar(SOLICITUD)).thenThrow(new AccesoFinancieroException(estado, "Acceso denegado"));

        mvc.perform(post(ConsultaSaldoController.RUTA).contentType(APPLICATION_JSON).content(JSON_VALIDO))
                .andExpect(status().is(estado.value()))
                .andExpect(jsonPath("$.error").value("Acceso denegado"))
                .andExpect(jsonPath("$.saldo").doesNotExist());
    }

    @Test
    void responde404SinRevelarSiLaCuentaEsDeOtroSocio() throws Exception {
        when(servicio.consultar(SOLICITUD)).thenThrow(new RecursoNoEncontradoException("Cuenta no disponible"));

        mvc.perform(post(ConsultaSaldoController.RUTA).contentType(APPLICATION_JSON).content(JSON_VALIDO))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Cuenta no disponible"))
                .andExpect(jsonPath("$.campos").isEmpty());
    }
}
