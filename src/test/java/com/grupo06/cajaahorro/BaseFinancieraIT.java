package com.grupo06.cajaahorro;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.grupo06.cajaahorro.config.DatosIniciales;
import com.grupo06.cajaahorro.controller.ConsultaSaldoController;
import com.grupo06.cajaahorro.model.Accion;
import com.grupo06.cajaahorro.model.Modulo;
import com.grupo06.cajaahorro.model.Perfil;
import com.grupo06.cajaahorro.model.Socio;
import com.grupo06.cajaahorro.model.Usuario;
import com.grupo06.cajaahorro.service.*;

import static org.mockito.Mockito.when;

/** El DDL y los datos de prueba se aplican exclusivamente al contenedor desechable de esta JVM. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"server.address=127.0.0.1", "spring.jpa.show-sql=false", "spring.jpa.open-in-view=false"})
abstract class BaseFinancieraIT {

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16");
    private static final String CLAVE = UUID.randomUUID().toString();
    protected static final JdbcTemplate admin;
    private static final HttpClient CLIENTE = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();

    static {
        POSTGRES.start();
        admin = new JdbcTemplate(new DriverManagerDataSource(POSTGRES.getJdbcUrl(),
                POSTGRES.getUsername(), POSTGRES.getPassword()));
        try {
            admin.execute(Files.readString(Path.of("db/DDL_SistemaCajasAhorro_Grupo06.sql")));
            admin.execute(Files.readString(Path.of("db/indices_financieros.sql")));
            admin.execute("CREATE ROLE operador_it LOGIN PASSWORD '" + CLAVE + "'");
            admin.execute(Files.readString(Path.of("db/seguridad/rol_financiero.sql"))
                    .replace(":\"rol\"", "operador_it"));
        } catch (IOException ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }

    @DynamicPropertySource
    static void configurar(DynamicPropertyRegistry propiedades) {
        propiedades.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        propiedades.add("spring.datasource.username", () -> "operador_it");
        propiedades.add("spring.datasource.password", () -> CLAVE);
    }

    @LocalServerPort protected int puerto;
    @Autowired protected JdbcTemplate jdbc;
    @MockitoBean protected SeguridadFinanciera seguridad;
    @MockitoBean protected ConfiguracionMovimiento configuracion;
    @MockitoBean protected LiquidacionAutorizada liquidacion;
    /** Los datos iniciales (perfiles, admin, plan de ejemplo) no se cargan: cada prueba prepara los suyos. */
    @MockitoBean DatosIniciales datosIniciales;
    @Autowired private TokenService tokens;
    private String token;
    private String tokenSocio;

    protected void prepararDatos() {
        admin.execute("""
                TRUNCATE perfil, socio, plancuentas RESTART IDENTITY CASCADE;
                INSERT INTO perfil(nombre, permisos, estado) VALUES ('Prueba', '{}', 'ACTIVO');
                INSERT INTO usuario(id_perfil, nombres, cedula, nombre_usuario, correo, clave_hash,
                                    estado, intentos_fallidos, fecha_creacion)
                VALUES (1, 'Operador de prueba', '0000000000', 'prueba', 'op@example.invalid',
                        'SIN_ACCESO', 'ACTIVO', 0, now());
                INSERT INTO plancuentas(codigo, nombre, nivel, naturaleza, estado)
                SELECT 'T'||i, 'Cuenta '||i, 1, 'ACTIVO', 'ACTIVO' FROM generate_series(1,5) i;
                INSERT INTO socio(cedula, nombres, apellidos, fecha_nacimiento, direccion, telefono,
                                  correo, estado, fecha_registro)
                VALUES ('0100000009','Socio','Sintético','1990-01-01','Prueba','0000000',
                        'socio@example.invalid','ACTIVO',now());
                INSERT INTO cuenta(id_socio,numero_cuenta,tipo_cuenta,fecha_apertura,saldo,saldo_pignorado,estado)
                VALUES (1,'AHO-2026-000001','AHORRO_VISTA',current_date,500.00,0.00,'ACTIVA');
                """);
    }

    protected void autorizarTodo() {
        when(seguridad.actual()).thenReturn(Optional.of(new SeguridadFinanciera.Identidad(
                1, 1, "0100000009", EnumSet.allOf(AccionFinanciera.class))));
    }

    /**
     * Token del operador de prueba (id 1) con todos los permisos: supera el filtro de SecurityConfig.
     * Qué puede hacer dentro de cada módulo lo siguen decidiendo los mocks de SeguridadFinanciera.
     */
    private String token() {
        if (token == null) {
            Perfil perfil = new Perfil();
            perfil.setNombre("PRUEBA");
            perfil.asignarMatriz(Arrays.stream(Modulo.values())
                    .collect(Collectors.toMap(Function.identity(), m -> EnumSet.allOf(Accion.class))));
            Usuario operador = new Usuario();
            operador.setIdUsuario(1);
            operador.setNombreUsuario("prueba");
            operador.setPerfil(perfil);
            token = tokens.emitir(operador).valor();
        }
        return token;
    }

    /**
     * Credencial del canal del socio (RF-012): la consulta de saldo no acepta tokens internos. Solo sirve
     * para superar el filtro; la identidad del socio la siguen decidiendo los mocks de SeguridadFinanciera.
     */
    private String tokenSocio() {
        if (tokenSocio == null) {
            Socio socio = new Socio();
            socio.setIdSocio(1);
            socio.setCedula("0100000009");
            tokenSocio = tokens.emitirSocio(socio).valor();
        }
        return tokenSocio;
    }

    private HttpRequest.Builder solicitud(String ruta) {
        String credencial = ruta.startsWith(ConsultaSaldoController.RUTA) ? tokenSocio() : token();
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + ruta)).timeout(Duration.ofSeconds(45))
                .header("Authorization", "Bearer " + credencial);
    }

    protected HttpResponse<String> post(String ruta, String json) throws Exception {
        return CLIENTE.send(solicitud(ruta).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)).build(), HttpResponse.BodyHandlers.ofString());
    }

    protected HttpResponse<byte[]> get(String ruta) throws Exception {
        return CLIENTE.send(solicitud(ruta).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
    }
}
