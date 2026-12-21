package com.grupo06.cajaahorro.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Cada excepción propia del sistema debe tener su respuesta en el manejador global. Si una se pierde
 * (por ejemplo al resolver un conflicto de merge), cae en el manejador general y responde 500.
 */
class ManejadorGlobalErroresTest {

    /** Excepciones propias que lanzan los servicios: ninguna debe responder 500. */
    private static final List<Class<? extends RuntimeException>> EXCEPCIONES_PROPIAS = List.of(
            AutenticacionException.class, AccesoFinancieroException.class,
            RecursoNoEncontradoException.class, ReglaNegocioException.class);

    private MockMvc mvc;

    @RestController
    static class ControladorDePrueba {
        @GetMapping("/login-fallido")
        void loginFallido() {
            throw new AutenticacionException(HttpStatus.UNAUTHORIZED, "Usuario o clave incorrectos");
        }

        @GetMapping("/bloqueado")
        void bloqueado() {
            throw new AutenticacionException(HttpStatus.LOCKED, "Usuario bloqueado");
        }

        @GetMapping("/acceso-denegado")
        void accesoDenegado() {
            throw new AccesoFinancieroException(HttpStatus.FORBIDDEN, "No tiene permiso");
        }

        @GetMapping("/demasiadas-consultas")
        void demasiadasConsultas() {
            throw new AccesoFinancieroException(HttpStatus.TOO_MANY_REQUESTS, "Demasiadas consultas");
        }

        @GetMapping("/con-parametro")
        void conParametro(@RequestParam String fecha) {
        }
    }

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.standaloneSetup(new ControladorDePrueba())
                .setControllerAdvice(new ManejadorGlobalErrores()).build();
    }

    @Test
    void todaExcepcionPropiaTieneSuManejador() {
        Set<Class<?>> manejadas = Arrays.stream(ManejadorGlobalErrores.class.getDeclaredMethods())
                .map(m -> m.getAnnotation(ExceptionHandler.class))
                .filter(a -> a != null)
                .flatMap(a -> Arrays.stream(a.value()))
                .collect(Collectors.toSet());
        assertThat(manejadas).containsAll(EXCEPCIONES_PROPIAS);
    }

    @Test
    void elManejadorNoTieneMetodosDuplicados() {
        List<String> nombres = Arrays.stream(ManejadorGlobalErrores.class.getDeclaredMethods())
                .filter(m -> m.isAnnotationPresent(ExceptionHandler.class)).map(Method::getName).toList();
        assertThat(nombres).doesNotHaveDuplicates();
    }

    @Test
    void loginFallidoResponde401YNo500() throws Exception {
        mvc.perform(get("/login-fallido")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Usuario o clave incorrectos"));
    }

    @Test
    void usuarioBloqueadoResponde423() throws Exception {
        mvc.perform(get("/bloqueado")).andExpect(status().isLocked());
    }

    @Test
    void accesoFinancieroConservaSuEstado() throws Exception {
        mvc.perform(get("/acceso-denegado")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("No tiene permiso"));
        mvc.perform(get("/demasiadas-consultas")).andExpect(status().isTooManyRequests());
    }

    @Test
    void parametroFaltanteResponde400() throws Exception {
        mvc.perform(get("/con-parametro")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.fecha").value("Indique el parámetro"));
    }
}
