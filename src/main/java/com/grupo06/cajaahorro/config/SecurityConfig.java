package com.grupo06.cajaahorro.config;

import static com.grupo06.cajaahorro.model.Accion.APROBAR;
import static com.grupo06.cajaahorro.model.Accion.CONSULTAR;
import static com.grupo06.cajaahorro.model.Accion.EDITAR;
import static com.grupo06.cajaahorro.model.Accion.REGISTRAR;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import com.grupo06.cajaahorro.model.Modulo;
import com.grupo06.cajaahorro.controller.ConsultaSaldoController;
import com.grupo06.cajaahorro.service.TokenService;
import com.grupo06.cajaahorro.service.UsuarioActual;

/**
 * Filtro único de control de acceso por perfil (RF-002, AD-04). Cada ruta declara su módulo y la
 * acción sale del verbo HTTP: GET = CONSULTAR, POST = REGISTRAR, PUT/PATCH/DELETE = EDITAR.
 * Las rutas que necesitan APROBAR, REVERSAR o EXPORTAR se declaran una por una antes de su módulo.
 */
@Configuration
public class SecurityConfig {

    private static final String[] RUTAS_PUBLICAS = {
            "/api/auth/login", "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**", "/error"
    };

    /**
     * Rutas que no exigen un permiso concreto: basta una sesión interna. La credencial del socio no
     * sirve aquí, aunque esté firmada por el sistema: solo abre la consulta de saldo.
     */
    private static final AuthorizationManager<RequestAuthorizationContext> SOLO_PERSONAL = (autenticacion, contexto) ->
            new AuthorizationDecision(new AuthenticationTrustResolverImpl().isAuthenticated(autenticacion.get())
                    && autenticacion.get().getAuthorities().stream()
                            .noneMatch(a -> TokenService.PERMISO_CONSULTA_SOCIO.equals(a.getAuthority())));

    @Bean
    SecurityFilterChain filtroSeguridad(HttpSecurity http, RespuestasSeguridad respuestas) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable) // API sin cookies: el token va en la cabecera
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(rutas -> {
                    rutas.requestMatchers(RUTAS_PUBLICAS).permitAll();

                    // Canal web del socio (RF-012, RNF-SEG-05): solo con la credencial del socio
                    rutas.requestMatchers(HttpMethod.POST, ConsultaSaldoController.RUTA)
                            .hasAuthority(TokenService.PERMISO_CONSULTA_SOCIO);

                    rutas.requestMatchers("/api/auth/**").access(SOLO_PERSONAL);

                    // Módulo 1: Configuración
                    porModulo(rutas, Modulo.USUARIOS, "/api/usuarios/**", "/api/perfiles/**");
                    porModulo(rutas, Modulo.PARAMETROS, "/api/parametros/**");
                    porModulo(rutas, Modulo.PLAN_CUENTAS, "/api/plan-cuentas/**");
                    porModulo(rutas, Modulo.TIPOS_APORTACION, "/api/tipos-aportacion/**");

                    // Módulo 2: Socios y cuentas
                    porModulo(rutas, Modulo.SOCIOS, "/api/socios/**", "/api/cuentas/**");

                    // Módulo 4: Créditos. Solo el Comité (CREDITOS:APROBAR) resuelve solicitudes (RNF-SEG-02).
                    rutas.requestMatchers(HttpMethod.POST, "/api/creditos/solicitudes/*/resolucion")
                            .hasAuthority(Modulo.CREDITOS.permiso(APROBAR));
                    porModulo(rutas, Modulo.CREDITOS, "/api/creditos/**");

                    // Módulo 6: Reportes de Kevin (RF-021, RF-022). Exportar PDF/XLSX exige además
                    // REPORTES:EXPORTAR, que se verifica en ServicioReportes.
                    rutas.requestMatchers(HttpMethod.GET, "/api/reportes/historial-ahorros",
                                    "/api/reportes/resumen-aportaciones", "/api/reportes/cartera-creditos")
                            .hasAuthority(Modulo.REPORTES.permiso(CONSULTAR));

                    // Los demás módulos agregan aquí sus rutas al integrarse (ver docs/seguridad.md).
                    rutas.anyRequest().access(SOLO_PERSONAL);
                })
                .oauth2ResourceServer(o -> o
                        .jwt(j -> j.jwtAuthenticationConverter(convertidorPermisos()))
                        .authenticationEntryPoint(respuestas)
                        .accessDeniedHandler(respuestas))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(respuestas)
                        .accessDeniedHandler(respuestas));
        return http.build();
    }

    /** Claves con hash BCrypt y sal aleatoria (RNF-SEG-04). */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** Convierte el claim "permisos" del token (MODULO:ACCION) en autoridades de Spring Security. */
    static JwtAuthenticationConverter convertidorPermisos() {
        JwtGrantedAuthoritiesConverter permisos = new JwtGrantedAuthoritiesConverter();
        permisos.setAuthoritiesClaimName(UsuarioActual.CLAIM_PERMISOS);
        permisos.setAuthorityPrefix("");
        JwtAuthenticationConverter convertidor = new JwtAuthenticationConverter();
        convertidor.setJwtGrantedAuthoritiesConverter(permisos);
        return convertidor;
    }

    private static void porModulo(
            AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry rutas,
            Modulo modulo, String... patrones) {
        rutas.requestMatchers(HttpMethod.GET, patrones).hasAuthority(modulo.permiso(CONSULTAR))
                .requestMatchers(HttpMethod.POST, patrones).hasAuthority(modulo.permiso(REGISTRAR))
                .requestMatchers(HttpMethod.PUT, patrones).hasAuthority(modulo.permiso(EDITAR))
                .requestMatchers(HttpMethod.PATCH, patrones).hasAuthority(modulo.permiso(EDITAR))
                .requestMatchers(HttpMethod.DELETE, patrones).hasAuthority(modulo.permiso(EDITAR));
    }
}
