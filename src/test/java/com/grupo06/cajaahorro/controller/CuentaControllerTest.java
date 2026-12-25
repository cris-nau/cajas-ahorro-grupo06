package com.grupo06.cajaahorro.controller;

import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.grupo06.cajaahorro.dto.AperturaCuentaRequest;
import com.grupo06.cajaahorro.dto.CambioEstadoCuentaRequest;
import com.grupo06.cajaahorro.dto.CuentaResponse;
import com.grupo06.cajaahorro.exception.ManejadorGlobalErrores;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.EstadoCuenta;
import com.grupo06.cajaahorro.model.TipoCuenta;
import com.grupo06.cajaahorro.service.CuentaService;

class CuentaControllerTest {

    private final CuentaService servicio = mock(CuentaService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new CuentaController(servicio))
            .setControllerAdvice(new ManejadorGlobalErrores()).build();

    private static CuentaResponse respuesta() {
        return new CuentaResponse(10, 1, "AHO-2026-000001", TipoCuenta.AHORRO_VISTA, LocalDate.of(2026, 1, 1),
                new BigDecimal("0.00"), new BigDecimal("0.00"), EstadoCuenta.ACTIVA);
    }

    @Test
    void abreUnaCuentaYResponde201() throws Exception {
        when(servicio.abrir(new AperturaCuentaRequest(1, TipoCuenta.AHORRO_VISTA))).thenReturn(respuesta());

        mvc.perform(post("/api/cuentas").contentType(APPLICATION_JSON)
                .content("{\"idSocio\":1,\"tipoCuenta\":\"AHORRO_VISTA\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.numeroCuenta").value("AHO-2026-000001"));
    }

    @Test
    void exigeSocioYTipoDeCuenta() throws Exception {
        mvc.perform(post("/api/cuentas").contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.idSocio").exists())
                .andExpect(jsonPath("$.campos.tipoCuenta").exists());
        verifyNoInteractions(servicio);
    }

    @Test
    void consultaPorIdNumeroYSocio() throws Exception {
        when(servicio.buscarPorId(10)).thenReturn(respuesta());
        when(servicio.buscarPorNumero("AHO-2026-000001")).thenReturn(respuesta());
        when(servicio.listarPorSocio(1)).thenReturn(List.of(respuesta()));

        mvc.perform(get("/api/cuentas/10")).andExpect(status().isOk()).andExpect(jsonPath("$.idSocio").value(1));
        mvc.perform(get("/api/cuentas/numero/AHO-2026-000001"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.idCuenta").value(10));
        mvc.perform(get("/api/cuentas/socio/1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].idCuenta").value(10));
    }

    @Test
    void responde409CuandoNoSePuedeCerrar() throws Exception {
        when(servicio.cambiarEstado(10, new CambioEstadoCuentaRequest(EstadoCuenta.CERRADA)))
                .thenThrow(new ReglaNegocioException("La cuenta tiene saldo", "estado"));

        mvc.perform(patch("/api/cuentas/10/estado").contentType(APPLICATION_JSON)
                .content("{\"estado\":\"CERRADA\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.estado").value("La cuenta tiene saldo"));
    }

    @Test
    void cambiaElEstadoDeUnaCuenta() throws Exception {
        when(servicio.cambiarEstado(10, new CambioEstadoCuentaRequest(EstadoCuenta.BLOQUEADA)))
                .thenReturn(respuesta());

        mvc.perform(patch("/api/cuentas/10/estado").contentType(APPLICATION_JSON)
                .content("{\"estado\":\"BLOQUEADA\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idCuenta").value(10));
    }
}
