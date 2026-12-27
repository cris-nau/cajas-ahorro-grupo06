package com.grupo06.cajaahorro.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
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

        @GetMapping("/regla-sin-campo")
        void reglaSinCampo() {
            throw new ReglaNegocioException("La cuenta tiene movimientos");
        }

        @GetMapping("/duplicado")
        void duplicado() {
            throw new DataIntegrityViolationException("insert", new IllegalStateException("uk_socio_cedula"));
        }

        @GetMapping("/fallo-interno")
        void falloInterno() {
            throw new IllegalStateException("jdbc:postgresql://localhost clave=secreta");
        }

        @GetMapping("/por-id/{id}")
        void porId(@PathVariable Integer id) {
        }

        @PostMapping("/con-cuerpo")
        void conCuerpo(@RequestBody List<Integer> ids) {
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

    @Test
    void reglaSinCampoResponde409SinDetalleDeCampos() throws Exception {
        mvc.perform(get("/regla-sin-campo")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.estado").value(409))
                .andExpect(jsonPath("$.error").value("La cuenta tiene movimientos"))
                .andExpect(jsonPath("$.campos").isEmpty());
    }

    @Test
    void datoDuplicadoEnLaBaseResponde409SinNombrarLaRestriccion() throws Exception {
        mvc.perform(get("/duplicado")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error")
                        .value("El registro entra en conflicto con otro ya existente (dato duplicado o en uso)"))
                .andExpect(content().string(not(containsString("uk_socio_cedula"))));
    }

    @Test
    void errorInesperadoResponde500SinExponerElDetalle() throws Exception {
        mvc.perform(get("/fallo-interno")).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("Ocurrió un error interno. Intente nuevamente."))
                .andExpect(jsonPath("$.campos").isEmpty())
                .andExpect(content().string(not(containsString("secreta"))));
    }

    @Test
    void valorDeLaRutaConOtroTipoResponde400() throws Exception {
        mvc.perform(get("/por-id/abc")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Parámetro inválido"))
                .andExpect(jsonPath("$.campos.id").value("Revise el formato o los valores permitidos"));
    }

    @Test
    void cuerpoJsonMalFormadoResponde400() throws Exception {
        mvc.perform(post("/con-cuerpo").contentType(MediaType.APPLICATION_JSON).content("[1,"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("El cuerpo de la solicitud no tiene un formato válido"));
    }
}
