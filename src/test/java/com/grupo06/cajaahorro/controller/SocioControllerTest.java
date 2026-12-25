package com.grupo06.cajaahorro.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.grupo06.cajaahorro.dto.CambioEstadoSocioRequest;
import com.grupo06.cajaahorro.dto.SocioRequest;
import com.grupo06.cajaahorro.dto.SocioResponse;
import com.grupo06.cajaahorro.exception.ManejadorGlobalErrores;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.model.EstadoSocio;
import com.grupo06.cajaahorro.service.SocioService;

class SocioControllerTest {

    private static final String JSON_VALIDO = """
            {"cedula":"1710034065","nombres":"Ana","apellidos":"Loja","fechaNacimiento":"1990-05-10",
             "direccion":"Calle Larga","telefono":"0991234567","correo":"ana@correo.com"}
            """;

    private final SocioService servicio = mock(SocioService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new SocioController(servicio))
            .setControllerAdvice(new ManejadorGlobalErrores()).build();

    private static SocioResponse respuesta() {
        return new SocioResponse(1, "1710034065", "Ana", "Loja", LocalDate.of(1990, 5, 10), "Calle Larga",
                "0991234567", "ana@correo.com", null, EstadoSocio.ACTIVO, LocalDateTime.of(2026, 1, 1, 8, 0));
    }

    @Test
    void registraUnSocioYResponde201() throws Exception {
        when(servicio.crear(any(SocioRequest.class))).thenReturn(respuesta());

        mvc.perform(post("/api/socios").contentType(APPLICATION_JSON).content(JSON_VALIDO))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idSocio").value(1))
                .andExpect(jsonPath("$.estado").value("ACTIVO"));
    }

    @Test
    void rechazaDatosInvalidosSinLlamarAlServicio() throws Exception {
        mvc.perform(post("/api/socios").contentType(APPLICATION_JSON)
                .content(JSON_VALIDO.replace("1710034065", "1710034064").replace("0991234567", "12")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.cedula").exists())
                .andExpect(jsonPath("$.campos.telefono").exists());
        verifyNoInteractions(servicio);
    }

    @Test
    void listaYBuscaSocios() throws Exception {
        when(servicio.listar("Loja")).thenReturn(List.of(respuesta()));
        when(servicio.buscarPorId(1)).thenReturn(respuesta());
        when(servicio.buscarPorCedula("1710034065")).thenReturn(respuesta());

        mvc.perform(get("/api/socios").param("apellidos", "Loja"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].apellidos").value("Loja"));
        mvc.perform(get("/api/socios/1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cedula").value("1710034065"));
        mvc.perform(get("/api/socios/cedula/1710034065"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.idSocio").value(1));
    }

    @Test
    void responde404SiElSocioNoExiste() throws Exception {
        when(servicio.buscarPorId(99)).thenThrow(new RecursoNoEncontradoException("No existe un socio con id 99"));

        mvc.perform(get("/api/socios/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("No existe un socio con id 99"));
    }

    @Test
    void editaYCambiaElEstado() throws Exception {
        when(servicio.actualizar(eq(1), any(SocioRequest.class))).thenReturn(respuesta());
        when(servicio.cambiarEstado(1, new CambioEstadoSocioRequest(EstadoSocio.INACTIVO))).thenReturn(respuesta());

        mvc.perform(put("/api/socios/1").contentType(APPLICATION_JSON).content(JSON_VALIDO))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/socios/1/estado").contentType(APPLICATION_JSON)
                .content("{\"estado\":\"INACTIVO\"}"))
                .andExpect(status().isOk());
        verify(servicio).actualizar(eq(1), any(SocioRequest.class));
        verify(servicio).cambiarEstado(1, new CambioEstadoSocioRequest(EstadoSocio.INACTIVO));
    }
}
