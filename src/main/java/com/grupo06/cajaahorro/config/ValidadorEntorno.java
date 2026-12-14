package com.grupo06.cajaahorro.config;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import com.grupo06.cajaahorro.dto.validacion.PoliticaClave;

/**
 * Revisa al arrancar que no se usen las credenciales de ejemplo del repositorio. En desarrollo solo
 * avisa; con el perfil "prod" (SPRING_PROFILES_ACTIVE=prod) la aplicación no arranca, porque con el
 * secreto público cualquiera podría fabricar un token de administrador.
 */
@Component
public class ValidadorEntorno implements InitializingBean {

    public static final String PERFIL_PRODUCCION = "prod";
    /** El secreto de desarrollo de application.properties contiene esta palabra. */
    static final String MARCA_DESARROLLO = "desarrollo";
    static final String CLAVE_ADMIN_EJEMPLO = "Admin2026";

    private static final Logger log = LoggerFactory.getLogger(ValidadorEntorno.class);

    private final Environment entorno;
    private final String secretoJwt;
    private final String claveAdmin;
    private final boolean datosDemo;

    public ValidadorEntorno(Environment entorno,
                            @Value("${app.jwt.secreto}") String secretoJwt,
                            @Value("${app.admin.clave-inicial:}") String claveAdmin,
                            @Value("${app.datos-demo:false}") boolean datosDemo) {
        this.entorno = entorno;
        this.secretoJwt = secretoJwt;
        this.claveAdmin = claveAdmin;
        this.datosDemo = datosDemo;
    }

    @Override
    public void afterPropertiesSet() {
        List<String> problemas = problemas();
        if (problemas.isEmpty()) {
            return;
        }
        String detalle = String.join("; ", problemas);
        if (entorno.matchesProfiles(PERFIL_PRODUCCION)) {
            throw new IllegalStateException("Configuración insegura para producción: " + detalle);
        }
        log.warn("Modo desarrollo: {}. No exponga esta instancia fuera de su equipo.", detalle);
    }

    List<String> problemas() {
        List<String> problemas = new ArrayList<>();
        if (secretoJwt.contains(MARCA_DESARROLLO)) {
            problemas.add("JWT_SECRETO usa el valor público de desarrollo");
        }
        if (CLAVE_ADMIN_EJEMPLO.equals(claveAdmin)) {
            problemas.add("ADMIN_CLAVE usa la clave de ejemplo");
        } else if (!claveAdmin.isEmpty() && !claveAdmin.matches(PoliticaClave.PATRON)) {
            problemas.add("ADMIN_CLAVE no cumple la política de claves");
        }
        if (datosDemo) {
            problemas.add("DATOS_DEMO está activo y crea usuarios con clave conocida");
        }
        return problemas;
    }
}
