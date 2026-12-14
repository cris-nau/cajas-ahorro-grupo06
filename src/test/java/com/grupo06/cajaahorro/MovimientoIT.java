package com.grupo06.cajaahorro;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Duration;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.IllegalTransactionStateException;
import com.grupo06.cajaahorro.dto.CambioEstadoCuentaRequest;
import com.grupo06.cajaahorro.model.EstadoCuenta;
import com.grupo06.cajaahorro.service.CuentaService;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;

import com.grupo06.cajaahorro.dto.MovimientoResponse;
import com.grupo06.cajaahorro.service.ConfiguracionMovimiento.Cuentas;
import com.grupo06.cajaahorro.service.ServicioContable;

import tools.jackson.databind.ObjectMapper;

import static com.grupo06.cajaahorro.model.TipoCuenta.*;
import static com.grupo06.cajaahorro.model.TipoMovimiento.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.when;

class MovimientoIT extends BaseFinancieraIT {

    private static final String BASE = "/api/movimientos/";
    private static final String DEPOSITAR = BASE + "ahorros/depositos";
    private static final String RETIRAR = BASE + "ahorros/retiros";
    private static final String APORTAR = BASE + "aportaciones/depositos";
    private static final String RETIRAR_APORTE = BASE + "aportaciones/retiros";

    @Autowired ObjectMapper json;
    @Autowired ServicioContable contable;
    @Autowired CuentaService cuentas;

    @Test
    void openApiDocumentaExitoYErroresDeVentanilla() throws Exception {
        var respuesta = get("/v3/api-docs");
        assertThat(respuesta.statusCode()).isEqualTo(200);
        var rutas = json.readTree(respuesta.body()).get("paths");
        for (String ruta : List.of(DEPOSITAR, RETIRAR, APORTAR, RETIRAR_APORTE)) {
            var respuestas = rutas.get(ruta).get("post").get("responses");
            for (String estado : List.of("200", "400", "401", "403", "404", "409")) {
                var esquema = respuestas.get(estado).get("content").get("application/json").get("schema");
                assertThat(esquema.get("$ref").asString()).endsWith(estado.equals("200")
                        ? "/MovimientoResponse" : "/ErrorResponse");
            }
        }
        assertThat(get("/swagger-ui.html").statusCode()).isEqualTo(200);
    }

    @Test
    void cierreEsperaYRevalidaElSaldoConfirmado() throws Exception {
        admin.update("UPDATE cuenta SET saldo=0 WHERE id_cuenta=1");
        try (Connection conexion = admin.getDataSource().getConnection();
             Statement bloqueo = conexion.createStatement();
             var pool = Executors.newSingleThreadExecutor()) {
            conexion.setAutoCommit(false);
            bloqueo.executeUpdate("UPDATE cuenta SET saldo=25 WHERE id_cuenta=1");
            var cierre = pool.submit(() -> cuentas.cambiarEstado(1, new CambioEstadoCuentaRequest(EstadoCuenta.CERRADA)));
            try {
                org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(8)).until(() ->
                        admin.queryForObject("""
                                SELECT EXISTS (SELECT 1 FROM pg_stat_activity
                                WHERE usename='operador_it' AND wait_event_type='Lock')
                                """, Boolean.class));
            } finally {
                conexion.commit();
            }
            assertThatThrownBy(() -> cierre.get(10, TimeUnit.SECONDS)).hasCauseInstanceOf(ReglaNegocioException.class);
        }
        saldo(1, "25");
        assertThat(jdbc.queryForObject("SELECT estado FROM cuenta WHERE id_cuenta=1", String.class)).isEqualTo("ACTIVA");
    }

    @Test
    void confirmacionYTiposNoAdmitenConversionesAmbiguas() throws Exception {
        enviar(DEPOSITAR, ahorro("20").replace("true", "1"), 400);
        enviar(DEPOSITAR, ahorro("20").replace("true", "\"true\""), 400);
        enviar(APORTAR, aporte(1, "20").replace("Aportacion\":1", "Aportacion\":1.99"), 400);
        verificarDiario(0);
    }

    @BeforeEach
    void ventanilla() {
        prepararDatos();
        autorizarTodo();
        admin.execute("""
                INSERT INTO cuenta(id_socio,numero_cuenta,tipo_cuenta,fecha_apertura,saldo,saldo_pignorado,estado)
                VALUES (1,'APO-1','APORTACION',current_date,0,0,'ACTIVA');
                INSERT INTO tipoaportacion(id_cuenta_contable,nombre,categoria,periodicidad,monto_minimo,
                                           es_monto_fijo,permite_retiro,estado)
                VALUES (3,'Libre','ORDINARIA','MENSUAL',10,false,true,'ACTIVO'),
                       (4,'Restringida','INGRESO','UNICA',50,true,false,'ACTIVO');
                """);
        LocalDate hoy = LocalDate.now();
        admin.update("""
                INSERT INTO parametro(id_usuario,codigo,nombre,valor,fecha_vigencia)
                VALUES (1,'TEST','Tope de prueba',25,?), (1,'TEST','Tope de prueba',300,?),
                       (1,'TEST','Tope de prueba',1,?)
                """, hoy.minusDays(10), hoy.minusDays(1), hoy.plusDays(5));
        when(configuracion.codigoLimiteDiario()).thenReturn("TEST");
        when(configuracion.cuentas(AHORRO_VISTA, DEPOSITO, null)).thenReturn(Optional.of(new Cuentas(1, 2)));
        when(configuracion.cuentas(AHORRO_VISTA, RETIRO, null)).thenReturn(Optional.of(new Cuentas(2, 1)));
        for (int id : List.of(3, 4)) {
            when(configuracion.cuentas(APORTACION, DEPOSITO, id)).thenReturn(Optional.of(new Cuentas(1, id)));
            when(configuracion.cuentas(APORTACION, RETIRO, id)).thenReturn(Optional.of(new Cuentas(id, 1)));
        }
    }

    private String ahorro(String monto) {
        return """
                {"numeroCuenta":"AHO-2026-000001","monto":%s,"concepto":"Ventanilla","confirmar":true}
                """.formatted(monto);
    }

    private String aporte(int tipo, String monto) {
        return """
                {"numeroCuenta":"APO-1","monto":%s,"concepto":"Prueba","confirmar":true,
                 "idTipoAportacion":%d,"periodo":"2026-11"}
                """.formatted(monto, tipo);
    }

    private String enviar(String ruta, String cuerpo, int estado) throws Exception {
        var respuesta = post(ruta, cuerpo);
        assertThat(respuesta.statusCode()).as("%s %s", ruta, respuesta.body()).isEqualTo(estado);
        if (estado >= 400) {
            assertThat(respuesta.body()).doesNotContain("Exception", "trace", "org.", "com.grupo06", "PSQL");
        }
        return respuesta.body();
    }

    private void saldo(int cuenta, String esperado) {
        assertThat(jdbc.queryForObject("SELECT saldo FROM cuenta WHERE id_cuenta=?", BigDecimal.class, cuenta))
                .isEqualByComparingTo(esperado);
    }

    private void verificarDiario(int cantidad) {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM movimiento", Integer.class)).isEqualTo(cantidad);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM asientocontable", Integer.class)).isEqualTo(cantidad);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM detalleasiento", Integer.class)).isEqualTo(cantidad * 2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM bitacoraauditoria", Integer.class)).isEqualTo(cantidad * 2);
        assertThat(jdbc.queryForList("""
                SELECT a.numero_asiento FROM asientocontable a JOIN movimiento m USING(id_asiento)
                JOIN detalleasiento d USING(id_asiento) GROUP BY a.numero_asiento, m.monto
                HAVING sum(debe) <> sum(haber) OR sum(debe) <> m.monto
                """)).isEmpty();
    }

    @Test
    void resumenSinEfectoConfirmacionAuditoriaYComprobanteEnTresFormatos() throws Exception {
        String solicitud = ahorro("100.00");
        var resumen = json.readValue(enviar(DEPOSITAR, solicitud.replace("true", "false"), 200), MovimientoResponse.class);
        assertThat(resumen.numeroComprobante()).isNull();
        assertThat(resumen.socio()).isEqualTo("Socio Sintético");
        assertThat(resumen.saldoPosterior()).isEqualByComparingTo("600.00");
        verificarDiario(0);
        saldo(1, "500.00");
        var cuerpo = enviar(DEPOSITAR, solicitud, 200);
        var recibo = json.readValue(cuerpo, MovimientoResponse.class);
        assertThat(recibo.numeroComprobante()).isEqualTo("1");
        assertThat(recibo.numeroAsiento()).isEqualTo(1L);
        saldo(1, "600.00");
        verificarDiario(1);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM bitacoraauditoria WHERE entidad_afectada='Movimiento' AND id_usuario=1
                AND valor_previo='500.00' AND valor_nuevo='600.00' AND id_registro_afectado=1
                """, Integer.class)).isOne();
        var dir = Files.createDirectories(Path.of("target/evidencia"));
        Files.writeString(dir.resolve("comprobante.json"), cuerpo);
        var pdf = get(BASE + "comprobantes/1");
        var xlsx = get(BASE + "comprobantes/1?formato=XLSX");
        assertThat(pdf.statusCode()).isEqualTo(200);
        assertThat(xlsx.statusCode()).isEqualTo(200);
        try (var documento = Loader.loadPDF(pdf.body());
             var libro = new XSSFWorkbook(new ByteArrayInputStream(xlsx.body()))) {
            assertThat(new PDFTextStripper().getText(documento)).contains("600.00", "100.00", "Ventanilla");
            assertThat(libro.getSheetAt(0).getRow(7).getCell(1).getRawValue()).isEqualTo("600.00");
        }
        Files.write(dir.resolve("comprobante.pdf"), pdf.body());
        Files.write(dir.resolve("comprobante.xlsx"), xlsx.body());
        enviar("/api/contabilidad/asientos/1/reverso", "", 409);
        saldo(1, "600");
    }

    @Test
    void rechazaErroresDeEntradaEstadoTipoYAcceso() throws Exception {
        for (String monto : List.of("0", "-1", "12.001", "null", "10000000000")) {
            enviar(DEPOSITAR, ahorro(monto), 400);
        }
        enviar(DEPOSITAR, ahorro("1").replace("true", "null"), 400);
        enviar(DEPOSITAR, ahorro("1").replace("AHO-2026-000001", "OTRA"), 404);
        enviar(DEPOSITAR, aporte(1, "20"), 409);
        enviar(APORTAR, ahorro("20"), 409);
        enviar(RETIRAR, ahorro("2").replace("Ventanilla", ""), 409);
        admin.update("UPDATE cuenta SET estado='BLOQUEADA' WHERE id_cuenta=1");
        enviar(DEPOSITAR, ahorro("1"), 409);
        when(seguridad.actual()).thenReturn(Optional.empty());
        enviar(DEPOSITAR, ahorro("1"), 401);
        assertThat(get(BASE + "comprobantes/1").statusCode()).isEqualTo(401);
        saldo(1, "500");
        verificarDiario(0);
    }

    @Test
    void topeVersionadoAcumuladoDisponibleYLimiteExacto() throws Exception {
        admin.update("UPDATE cuenta SET saldo_pignorado=350 WHERE id_cuenta=1");
        enviar(RETIRAR, ahorro("150.01"), 409);
        enviar(RETIRAR, ahorro("150"), 200);
        saldo(1, "350");
        admin.update("UPDATE cuenta SET saldo_pignorado=0 WHERE id_cuenta=1");
        enviar(RETIRAR, ahorro("150.01"), 409);
        enviar(RETIRAR, ahorro("150"), 200);
        admin.update("INSERT INTO parametro(id_usuario,codigo,nombre,valor,fecha_vigencia) VALUES (1,'TEST','IT',301,?)",
                LocalDate.now());
        enviar(RETIRAR, ahorro("1.00"), 200);
        when(configuracion.codigoLimiteDiario()).thenReturn("AUSENTE");
        enviar(RETIRAR, ahorro("0.01"), 409);
        saldo(1, "199");
        verificarDiario(3);
    }

    @Test
    void respetaMinimoFijoPeriodoSocioYRetiroPorTipo() throws Exception {
        enviar(APORTAR, aporte(1, "9.99"), 409);
        enviar(APORTAR, aporte(2, "50.01"), 409);
        enviar(APORTAR, aporte(1, "10").replace("2026-11", "2026-13"), 400);
        enviar(APORTAR, aporte(1, "10").replace("\"2026-11\"", "null"), 409);
        admin.update("UPDATE tipoaportacion SET estado='INACTIVO' WHERE id_tipo_aportacion=1");
        enviar(APORTAR, aporte(1, "10"), 409);
        admin.update("UPDATE tipoaportacion SET estado='ACTIVO'");
        admin.update("UPDATE socio SET estado='INACTIVO'");
        enviar(APORTAR, aporte(1, "10"), 409);
        admin.update("UPDATE socio SET estado='ACTIVO'");
        enviar(APORTAR, aporte(1, "10"), 200);
        enviar(APORTAR, aporte(2, "50"), 200);
        assertThat(jdbc.queryForList("SELECT periodo FROM movimiento", String.class)).containsOnly("2026-11");
        enviar(RETIRAR_APORTE, aporte(1, "10.01"), 409);
        enviar(RETIRAR_APORTE, aporte(2, "50").replace("{", "{\"liquidacion\":true,"), 409);
        when(liquidacion.verificar(1, 2, 2, new BigDecimal("50.00"))).thenReturn(true);
        enviar(RETIRAR_APORTE, aporte(2, "50.00").replace("true", "false"), 200);
        saldo(2, "60");
        enviar(RETIRAR_APORTE, aporte(2, "50"), 200);
        enviar(RETIRAR_APORTE, aporte(1, "10"), 200);
        saldo(2, "0");
        verificarDiario(4);
    }

    @Test
    void aportesPignoradosOBajoGarantiaNoSeRetiran() throws Exception {
        enviar(APORTAR, aporte(1, "100"), 200);
        admin.execute("""
                INSERT INTO solicitudcredito(id_socio,id_usuario_registra,id_cuenta_garantia,numero_solicitud,
                    monto_solicitado,numero_cuotas,frecuencia,destino,fecha_solicitud,estado)
                    VALUES (1,1,2,'S-IT',100,1,'MENSUAL','Prueba',now(),'APROBADO');
                INSERT INTO credito(id_solicitud,numero_credito,monto_aprobado,tasa_interes,fecha_base,saldo_capital,estado)
                    VALUES (1,'C-IT',100,0,current_date,100,'VIGENTE');
                """);
        enviar(RETIRAR_APORTE, aporte(1, "10"), 409);
        admin.update("UPDATE credito SET estado='VENCIDO'");
        enviar(RETIRAR_APORTE, aporte(1, "10"), 409);
        admin.update("UPDATE credito SET estado='CANCELADO', saldo_capital=0");
        admin.update("UPDATE cuenta SET saldo_pignorado=1 WHERE id_cuenta=2");
        enviar(RETIRAR_APORTE, aporte(1, "10"), 409);
        admin.update("UPDATE cuenta SET saldo_pignorado=0 WHERE id_cuenta=2");
        enviar(RETIRAR_APORTE, aporte(1, "100.01"), 409);
        enviar(RETIRAR_APORTE, aporte(1, "50"), 200);
        saldo(2, "50");
        verificarDiario(2);
    }

    @Test
    void sinMapeoSinPlanActivoOSinTransaccionNoContabiliza() throws Exception {
        assertThatThrownBy(() -> contable.automatico(1, null, "", "", List.of()))
                .isInstanceOf(IllegalTransactionStateException.class);
        when(configuracion.cuentas(AHORRO_VISTA, DEPOSITO, null)).thenReturn(Optional.empty());
        enviar(DEPOSITAR, ahorro("20"), 409);
        when(configuracion.cuentas(AHORRO_VISTA, DEPOSITO, null)).thenReturn(Optional.of(new Cuentas(1, 2)));
        admin.update("UPDATE plancuentas SET estado='INACTIVO' WHERE id_cuenta_contable=2");
        enviar(DEPOSITAR, ahorro("20"), 409);
        verificarDiario(0);
        saldo(1, "500");
    }

    @ParameterizedTest
    @ValueSource(strings = {"movimiento", "bitacoraauditoria"})
    void revierteTrasFallarLaInsercionOInterrumpirseLaConexion(String tabla) throws Exception {
        // Solo en el PostgreSQL desechable. La segunda falla corta la propia conexión al auditar el movimiento.
        String condicion = tabla.equals("movimiento") ? "" : "WHEN (NEW.entidad_afectada='Movimiento')";
        String error = tabla.equals("movimiento") ? "RAISE EXCEPTION 'Fallo simulado';"
                : "PERFORM pg_terminate_backend(pg_backend_pid());";
        admin.execute("""
                CREATE OR REPLACE FUNCTION falla_it() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN %s RETURN NEW; END; $$;
                CREATE TRIGGER inyectar BEFORE INSERT ON %s FOR EACH ROW %s EXECUTE FUNCTION falla_it();
                """.formatted(error, tabla, condicion));
        try {
            enviar(DEPOSITAR, ahorro("100"), 500);
            verificarDiario(0);
            saldo(1, "500");
        } finally {
            admin.execute("DROP TRIGGER inyectar ON " + tabla);
        }
        enviar(DEPOSITAR, ahorro("100"), 200);
        verificarDiario(1);
        saldo(1, "600");
    }

    @Test
    void rolSinPropiedadNoPuedeAlterarHistorial() throws Exception {
        enviar(DEPOSITAR, ahorro("100"), 200);
        assertThat(jdbc.queryForObject("SELECT current_user", String.class)).isEqualTo("operador_it");
        for (String tabla : List.of("asientocontable", "detalleasiento", "bitacoraauditoria", "movimiento")) {
            for (String orden : List.of("UPDATE " + tabla + " SET " + columna(tabla), "DELETE FROM " + tabla)) {
                assertThatThrownBy(() -> jdbc.execute(orden)).rootCause().isInstanceOfSatisfying(SQLException.class,
                        ex -> assertThat(ex.getSQLState()).isEqualTo("42501"));
            }
        }
        verificarDiario(1);
    }

    private String columna(String tabla) {
        return switch (tabla) {
            case "asientocontable" -> "glosa='Cambio'";
            case "detalleasiento" -> "debe=debe";
            case "movimiento" -> "concepto='Cambio'";
            default -> "accion='Cambio'";
        };
    }

    @ParameterizedTest
    @ValueSource(strings = {"200", "275"})
    void dosRetirosSimultaneosNoExcedenTopeNiDisponible(String monto) throws Exception {
        if (monto.equals("275")) {
            admin.update("UPDATE parametro SET valor=1000");
        }
        var barrera = new CyclicBarrier(2);
        Callable<Integer> retiro = () -> {
            barrera.await(10, TimeUnit.SECONDS);
            return post(RETIRAR, ahorro(monto)).statusCode();
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            var resultados = pool.invokeAll(List.of(retiro, retiro), 30, TimeUnit.SECONDS);
            assertThat(List.of(resultados.getFirst().get(), resultados.getLast().get())).containsExactlyInAnyOrder(200, 409);
        }
        saldo(1, monto.equals("275") ? "225" : "300");
        verificarDiario(1);
    }

    @Test
    void numeracionUnicaConOperacionesParalelas() throws Exception {
        admin.update("""
                INSERT INTO cuenta(id_socio,numero_cuenta,tipo_cuenta,fecha_apertura,saldo,saldo_pignorado,estado)
                SELECT 1,'IT-'||n,'AHORRO_VISTA',current_date,0,0,'ACTIVA' FROM generate_series(1,20) n
                """);
        var inicio = new CyclicBarrier(20);
        try (var pool = Executors.newFixedThreadPool(20)) {
            List<Future<Integer>> resultados = new ArrayList<>();
            for (int i = 1; i <= 20; i++) {
                String solicitud = ahorro("0.01").replace("AHO-2026-000001", "IT-" + i);
                resultados.add(pool.submit(() -> {
                    inicio.await(15, TimeUnit.SECONDS);
                    return post(DEPOSITAR, solicitud).statusCode();
                }));
            }
            for (var r : resultados) assertThat(r.get(30, TimeUnit.SECONDS)).isEqualTo(200);
        }
        verificarDiario(20);
        assertThat(jdbc.queryForObject("SELECT count(distinct numero_asiento) FROM asientocontable", Integer.class))
                .isEqualTo(20);
        assertThat(jdbc.queryForObject("SELECT count(distinct numero_comprobante) FROM movimiento", Integer.class))
                .isEqualTo(20);
    }

    @Test
    @EnabledIfSystemProperty(named = "medir", matches = "true")
    void cronometraCienDepositosYCienRetiros() throws Exception {
        var registro = new StringBuilder("operacion,numero,tiempo_ms\n");
        for (String ruta : List.of(DEPOSITAR, RETIRAR)) {
            for (int i = 1; i <= 100; i++) {
                long antes = System.nanoTime();
                enviar(ruta, ahorro("1.00"), 200);
                long ms = Duration.ofNanos(System.nanoTime() - antes).toMillis();
                registro.append(ruta).append(',').append(i).append(',').append(ms).append('\n');
            }
        }
        saldo(1, "500");
        verificarDiario(200);
        Files.writeString(Files.createDirectories(Path.of("target/evidencia")).resolve("tiempos-movimientos.csv"), registro);
    }
}
