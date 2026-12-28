package com.grupo06.cajaahorro;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.time.Duration;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.SpringApplicationRunListener;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Arranca la aplicación por CajaahorroApplication.main, como en producción, sobre una base vacía con el DDL.
 * Comprueba la carga inicial de DatosIniciales y que un segundo arranque no duplique nada.
 */
class ArranqueIT {

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16");
    private static JdbcTemplate base;

    /** main no devuelve el contexto: el gancho de Spring Boot lo recibe al terminar el arranque para cerrarlo. */
    private static volatile ConfigurableApplicationContext contexto;

    @BeforeAll
    static void baseVacia() throws Exception {
        POSTGRES.start();
        base = new JdbcTemplate(new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                POSTGRES.getPassword()));
        base.execute(Files.readString(Path.of("db/DDL_SistemaCajasAhorro_Grupo06.sql")));
    }

    @AfterAll
    static void detener() {
        POSTGRES.stop();
    }

    @AfterEach
    void cerrar() {
        if (contexto != null) {
            contexto.close();
            contexto = null;
        }
    }

    private static void arrancar() {
        String[] argumentos = {
                "--spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                "--spring.datasource.username=" + POSTGRES.getUsername(),
                "--spring.datasource.password=" + POSTGRES.getPassword(),
                "--server.port=0", "--server.address=127.0.0.1", "--spring.jpa.show-sql=false"};
        SpringApplication.withHook(aplicacion -> new SpringApplicationRunListener() {
            @Override
            public void ready(ConfigurableApplicationContext listo, Duration tiempo) {
                contexto = listo;
            }
        }, () -> CajaahorroApplication.main(argumentos));
        assertThat(contexto).isNotNull();
        assertThat(contexto.isActive()).isTrue();
    }

    private static int contar(String sql) {
        return base.queryForObject(sql, Integer.class);
    }

    @Test
    void elArranqueCargaLosDatosInicialesUnaSolaVez() {
        arrancar();

        // Perfiles base, administrador, usuarios de prueba, plan de cuentas, parámetros y tipos de aportación.
        assertThat(base.queryForList("SELECT nombre FROM perfil ORDER BY nombre", String.class))
                .containsExactly("ADMINISTRADOR", "CAJERO", "COMITE_CREDITO", "CONTADOR", "GERENCIA");
        assertThat(base.queryForList("SELECT nombre_usuario FROM usuario ORDER BY nombre_usuario", String.class))
                .containsExactly("admin", "cajero", "comite", "contador", "gerente");
        // La clave inicial del administrador se guarda como hash, nunca en texto plano.
        assertThat(base.queryForObject("SELECT clave_hash FROM usuario WHERE nombre_usuario = 'admin'", String.class))
                .startsWith("$2").doesNotContain("Admin2026");
        assertThat(base.queryForList("SELECT codigo FROM plancuentas", String.class))
                .contains("1101", "1402", "2101", "5104");
        assertThat(base.queryForList("SELECT DISTINCT codigo FROM parametro", String.class))
                .contains("MONTO_MAXIMO_CREDITO", "PLAZO_MAXIMO_CREDITO", "TASA_ACTIVA", "TASA_MORA",
                        "LIMITE_DIARIO_RETIRO");
        assertThat(contar("SELECT count(*) FROM tipoaportacion")).isPositive();

        String conteo = """
                SELECT (SELECT count(*) FROM perfil) + (SELECT count(*) FROM usuario) * 100
                     + (SELECT count(*) FROM plancuentas) * 10000 + (SELECT count(*) FROM parametro) * 1000000
                     + (SELECT count(*) FROM tipoaportacion) * 100000000
                """;
        long antes = base.queryForObject(conteo, Long.class);
        cerrar();

        arrancar();
        assertThat(base.queryForObject(conteo, Long.class)).as("un segundo arranque no duplica datos").isEqualTo(antes);
    }
}
