package com.grupo06.cajaahorro.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.grupo06.cajaahorro.exception.AccesoFinancieroException;

class LimiteConsultasSaldoTest {

    private final AtomicLong reloj = new AtomicLong();
    private final LimiteConsultasSaldo limite = new LimiteConsultasSaldo(reloj::get);

    @Test
    void aplicaVentanaMovilPorIpInclusoSiCambiaElEncabezadoDeReenvio() {
        var solicitud = new MockHttpServletRequest();
        solicitud.setRemoteAddr("192.0.2.1");
        var respuesta = new MockHttpServletResponse();
        assertThat(limite.preHandle(solicitud, respuesta, this)).isTrue();
        assertThat(respuesta.getHeader(HttpHeaders.CACHE_CONTROL)).isEqualTo("no-store");

        reloj.set(Duration.ofSeconds(59).toNanos());
        for (int i = 0; i < 9; i++) {
            assertThat(limite.preHandle(solicitud, respuesta, this)).isTrue();
        }
        solicitud.addHeader("X-Forwarded-For", "192.0.2.2");
        assertThatThrownBy(() -> limite.preHandle(solicitud, respuesta, this))
                .isInstanceOf(AccesoFinancieroException.class);
        solicitud.setRemoteAddr("192.0.2.2");
        assertThat(limite.preHandle(solicitud, respuesta, this)).isTrue();

        solicitud.setRemoteAddr("192.0.2.1");
        reloj.set(Duration.ofSeconds(60).toNanos());
        assertThat(limite.preHandle(solicitud, respuesta, this)).isTrue();
        assertThatThrownBy(() -> limite.preHandle(solicitud, respuesta, this))
                .isInstanceOf(AccesoFinancieroException.class);
        reloj.set(Duration.ofSeconds(120).toNanos());
        assertThat(limite.preHandle(solicitud, respuesta, this)).isTrue();
    }

    @Test
    void soloDiezSolicitudesConcurrentesDeLaMismaIpPasan() {
        long admitidas = IntStream.range(0, 50).parallel().filter(i -> {
            try {
                return limite.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(), this);
            } catch (AccesoFinancieroException ex) {
                return false;
            }
        }).count();
        assertThat(admitidas).isEqualTo(10);
    }
}
