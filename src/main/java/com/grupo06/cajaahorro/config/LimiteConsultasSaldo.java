package com.grupo06.cajaahorro.config;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.SequencedMap;
import java.util.function.LongSupplier;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.grupo06.cajaahorro.controller.ConsultaSaldoController;
import com.grupo06.cajaahorro.exception.AccesoFinancieroException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Ventana móvil por IP para una instancia de la API (RNF-SEG-05). */
@Component
public class LimiteConsultasSaldo implements WebMvcConfigurer, HandlerInterceptor {

    private static final int MAXIMO = 10;
    private static final long MINUTO = Duration.ofMinutes(1).toNanos();
    private final SequencedMap<String, Deque<Long>> consultas = new LinkedHashMap<>();
    private final LongSupplier reloj;

    public LimiteConsultasSaldo() {
        this(System::nanoTime);
    }

    LimiteConsultasSaldo(LongSupplier reloj) {
        this.reloj = reloj;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns(ConsultaSaldoController.RUTA);
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        registrar(request.getRemoteAddr());
        return true;
    }

    private synchronized void registrar(String ip) {
        long ahora = reloj.getAsLong();
        // El mapa está ordenado por última petición admitida, para expirar IP inactivas sin recorrerlo completo.
        while (!consultas.isEmpty() && ahora - consultas.firstEntry().getValue().getLast() >= MINUTO) {
            consultas.pollFirstEntry();
        }
        Deque<Long> tiempos = consultas.get(ip);
        if (tiempos == null) {
            tiempos = new ArrayDeque<>(MAXIMO);
        }
        while (!tiempos.isEmpty() && ahora - tiempos.getFirst() >= MINUTO) {
            tiempos.removeFirst();
        }
        if (tiempos.size() >= MAXIMO) {
            throw new AccesoFinancieroException(HttpStatus.TOO_MANY_REQUESTS, "Se alcanzó el límite de consultas");
        }
        tiempos.addLast(ahora);
        consultas.putLast(ip, tiempos);
    }
}
