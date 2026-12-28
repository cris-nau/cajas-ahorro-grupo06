package com.grupo06.cajaahorro;

import static com.grupo06.cajaahorro.model.TipoCuenta.APORTACION;
import static com.grupo06.cajaahorro.model.TipoMovimiento.DEPOSITO;
import static com.grupo06.cajaahorro.model.TipoMovimiento.RETIRO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;

import com.grupo06.cajaahorro.model.Accion;
import com.grupo06.cajaahorro.model.Modulo;
import com.grupo06.cajaahorro.model.Perfil;
import com.grupo06.cajaahorro.model.Usuario;
import com.grupo06.cajaahorro.service.ConfiguracionMovimiento.Cuentas;
import com.grupo06.cajaahorro.service.TokenService;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Créditos (RF-013 a RF-017) y reportes (RF-021, RF-022) contra PostgreSQL 16, con el rol de aplicación
 * limitado de producción: rol_financiero.sql y luego rol_creditos.sql. Así se ejecutan las consultas SQL
 * reales de CreditoRepository y ReporteRepository, que las pruebas unitarias simulan con Mockito.
 */
class CreditosReportesIT extends BaseFinancieraIT {

    private static final String CEDULA = "0100000009";
    private static final String AHORRO = "AHO-2026-000001";
    private static final LocalDate HOY = LocalDate.now();

    @Autowired ObjectMapper json;
    @Autowired TokenService tokens;

    @BeforeAll
    static void permisosDeCreditos() throws Exception {
        admin.execute(Files.readString(Path.of("db/seguridad/rol_creditos.sql")).replace(":\"rol\"", "operador_it"));
    }

    @BeforeEach
    void caja() {
        prepararDatos();
        autorizarTodo();
        admin.update("UPDATE cuenta SET saldo = 0 WHERE numero_cuenta = ?", AHORRO);
        // Separación de funciones: la solicitud la registra el operador 1 y la resuelve otro usuario (Comité).
        admin.execute("""
                INSERT INTO usuario(id_perfil, nombres, cedula, nombre_usuario, correo, clave_hash,
                                    estado, intentos_fallidos, fecha_creacion)
                VALUES (1, 'Comité de prueba', '0000000001', 'comite', 'comite@example.invalid',
                        'SIN_ACCESO', 'ACTIVO', 0, now());
                """);
        // Cuentas del mapeo contable de créditos (application.properties) y parámetros de RF-004.
        admin.execute("""
                INSERT INTO plancuentas(codigo, nombre, nivel, naturaleza, estado) VALUES
                  ('1101','Caja',1,'ACTIVO','ACTIVO'), ('1402','Cartera de créditos',1,'ACTIVO','ACTIVO'),
                  ('2101','Depósitos de ahorro',1,'PASIVO','ACTIVO'), ('5104','Intereses de cartera',1,'INGRESO','ACTIVO');
                INSERT INTO cuenta(id_socio,numero_cuenta,tipo_cuenta,fecha_apertura,saldo,saldo_pignorado,estado)
                VALUES (1,'APO-1','APORTACION',current_date,0,0,'ACTIVA');
                INSERT INTO tipoaportacion(id_cuenta_contable,nombre,categoria,periodicidad,monto_minimo,
                                           es_monto_fijo,permite_retiro,estado)
                VALUES (3,'Ordinaria mensual','ORDINARIA','MENSUAL',10,false,true,'ACTIVO'); -- id 1, cuenta contable 3
                """);
        admin.update("""
                INSERT INTO parametro(id_usuario,codigo,nombre,valor,fecha_vigencia) VALUES
                  (1,'MONTO_MAXIMO_CREDITO','Monto máximo',5000,?), (1,'PLAZO_MAXIMO_CREDITO','Plazo máximo',60,?),
                  (1,'TASA_ACTIVA','Tasa activa',12,?), (1,'TASA_MORA','Tasa de mora',3,?)
                """, HOY.minusDays(30), HOY.minusDays(30), HOY.minusDays(30), HOY.minusDays(30));
        when(configuracion.cuentas(APORTACION, DEPOSITO, 3)).thenReturn(Optional.of(new Cuentas(1, 3)));
        when(configuracion.cuentas(APORTACION, RETIRO, 3)).thenReturn(Optional.of(new Cuentas(3, 1)));
    }

    /** Token del usuario 2, que hace de Comité de crédito. */
    private String tokenComite() {
        Perfil perfil = new Perfil();
        perfil.setNombre("COMITE_CREDITO");
        perfil.asignarMatriz(Arrays.stream(Modulo.values())
                .collect(Collectors.toMap(Function.identity(), m -> EnumSet.allOf(Accion.class))));
        Usuario comite = new Usuario();
        comite.setIdUsuario(2);
        comite.setNombreUsuario("comite");
        comite.setPerfil(perfil);
        return tokens.emitir(comite).valor();
    }

    private JsonNode resolver(String solicitud) throws Exception {
        return resolver(solicitud, "APROBADO");
    }

    private JsonNode resolver(String solicitud, String decision) throws Exception {
        HttpResponse<String> r = HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + puerto + "/api/creditos/solicitudes/" + solicitud + "/resolucion"))
                .header("Authorization", "Bearer " + tokenComite()).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"decision\":\"" + decision + "\",\"dictamen\":\"Revisado por el Comité\"}")).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(r.statusCode()).as("resolución %s", r.body()).isEqualTo(200);
        return json.readTree(r.body());
    }

    private JsonNode enviar(String ruta, String cuerpo, int estado) throws Exception {
        var respuesta = post(ruta, cuerpo);
        assertThat(respuesta.statusCode()).as("%s %s", ruta, respuesta.body()).isEqualTo(estado);
        return json.readTree(respuesta.body());
    }

    private JsonNode consultar(String ruta) throws Exception {
        var respuesta = get(ruta);
        String cuerpo = new String(respuesta.body(), StandardCharsets.UTF_8);
        assertThat(respuesta.statusCode()).as("%s %s", ruta, cuerpo).isEqualTo(200);
        return json.readTree(cuerpo);
    }

    private String solicitar(String monto) throws Exception {
        return enviar("/api/creditos/solicitudes", """
                {"cedula":"%s","monto":%s,"numeroCuotas":12,"frecuencia":"MENSUAL","destino":"Capital de trabajo"}
                """.formatted(CEDULA, monto), 201).get("numeroSolicitud").asString();
    }

    /** Solicita, aprueba y desembolsa en la cuenta de ahorros; devuelve el número de crédito. */
    private String creditoVigente(String monto) throws Exception {
        String solicitud = solicitar(monto);
        String credito = resolver(solicitud).get("numeroCredito").asString();
        enviar("/api/creditos/" + credito + "/desembolso",
                "{\"modalidad\":\"ACREDITACION\",\"numeroCuentaAhorro\":\"" + AHORRO + "\",\"confirmar\":true}", 200);
        return credito;
    }

    @Test
    void flujoCompletoDelCreditoConLasConsultasReales() throws Exception {
        String solicitud = solicitar("1200");
        assertThat(solicitud).matches("SOL-\\d{4}-\\d{6}");
        // tieneSolicitudPendiente: una segunda solicitud se rechaza mientras la primera espera al Comité.
        assertThat(enviar("/api/creditos/solicitudes", """
                {"cedula":"%s","monto":500,"numeroCuotas":6,"frecuencia":"MENSUAL","destino":"Otro"}
                """.formatted(CEDULA), 409).get("error").asString())
                .isEqualTo("El socio ya tiene una solicitud pendiente de evaluación");
        assertThat(consultar("/api/creditos/solicitudes?estado=PENDIENTE_EVALUACION")).hasSize(1);
        JsonNode evaluacion = consultar("/api/creditos/solicitudes/" + solicitud + "/evaluacion");
        assertThat(evaluacion.get("historialCreditos")).isEmpty();
        assertThat(evaluacion.get("tasaVigente").decimalValue()).isEqualByComparingTo("12");

        // Quien registró la solicitud no puede resolverla.
        assertThat(enviar("/api/creditos/solicitudes/" + solicitud + "/resolucion",
                "{\"decision\":\"APROBADO\",\"dictamen\":\"Cumple capacidad de pago\"}", 409)
                .get("error").asString()).isEqualTo("Quien registró la solicitud no puede resolverla");
        String credito = resolver(solicitud).get("numeroCredito").asString();
        assertThat(credito).matches("CRE-\\d{4}-\\d{6}");
        JsonNode aprobado = consultar("/api/creditos/" + credito);
        assertThat(aprobado.get("cuotas")).hasSize(12);
        assertThat(aprobado.get("cuotas").get(11).get("saldoCapital").decimalValue()).isEqualByComparingTo("0");

        JsonNode desembolso = enviar("/api/creditos/" + credito + "/desembolso",
                "{\"modalidad\":\"ACREDITACION\",\"numeroCuentaAhorro\":\"" + AHORRO + "\",\"confirmar\":true}", 200);
        assertThat(desembolso.get("estado").asString()).isEqualTo("VIGENTE");
        assertThat(jdbc.queryForObject("SELECT saldo FROM cuenta WHERE numero_cuenta = ?", BigDecimal.class, AHORRO))
                .isEqualByComparingTo("1200");

        JsonNode pago = enviar("/api/creditos/" + credito + "/pagos", "{\"cuotas\":1,\"confirmar\":true}", 200);
        assertThat(pago.get("estado").asString()).isEqualTo("VIGENTE");
        assertThat(pago.get("saldoCapital").decimalValue()).isLessThan(new BigDecimal("1200"));
        JsonNode cancelado = enviar("/api/creditos/" + credito + "/pagos", "{\"cuotas\":11,\"confirmar\":true}", 200);
        assertThat(cancelado.get("estado").asString()).isEqualTo("CANCELADO");
        assertThat(cancelado.get("saldoCapital").decimalValue()).isEqualByComparingTo("0");

        // creditos() y creditosDelSocio(), ahora con un crédito en el historial.
        JsonNode delSocio = consultar("/api/creditos?cedula=" + CEDULA + "&estado=CANCELADO");
        assertThat(delSocio).hasSize(1);
        assertThat(delSocio.get(0).get("numeroCredito").asString()).isEqualTo(credito);
        assertThat(consultar("/api/creditos?estado=VIGENTE")).isEmpty();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM cuotaamortizacion WHERE estado = 'PAGADA'", Integer.class))
                .isEqualTo(12);
    }

    @Test
    void unaCuotaVencidaBloqueaNuevasSolicitudesYApareceEnLaCartera() throws Exception {
        String credito = creditoVigente("4800");
        // Con el crédito al día, el socio sí puede volver a solicitar (las cuotas futuras no son mora).
        String alDia = solicitar("300");
        resolver(alDia, "RECHAZADO");
        admin.update("""
                UPDATE cuotaamortizacion SET fecha_vencimiento = ? WHERE numero_cuota = 1
                  AND id_credito = (SELECT id_credito FROM credito WHERE numero_credito = ?)
                """, HOY.minusDays(100), credito);

        // tieneCreditoEnMora (RF-013: sin impedimentos).
        assertThat(enviar("/api/creditos/solicitudes", """
                {"cedula":"%s","monto":300,"numeroCuotas":6,"frecuencia":"MENSUAL","destino":"Otro"}
                """.formatted(CEDULA), 409).get("error").asString())
                .isEqualTo("El socio tiene un crédito con cuotas vencidas");

        BigDecimal capital = admin.queryForObject("""
                SELECT capital FROM cuotaamortizacion WHERE numero_cuota = 1
                  AND id_credito = (SELECT id_credito FROM credito WHERE numero_credito = ?)
                """, BigDecimal.class, credito);
        JsonNode cartera = consultar("/api/reportes/cartera-creditos?desde=" + HOY.minusDays(1) + "&hasta=" + HOY);
        JsonNode fila = cartera.get("creditos").get(0);
        assertThat(cartera.get("creditos")).hasSize(1);
        assertThat(fila.get("estado").asString()).isEqualTo("VENCIDO");
        assertThat(fila.get("cuotasVencidas").asInt()).isEqualTo(1);
        assertThat(fila.get("diasMora").asInt()).isEqualTo(100);
        // Misma fórmula que CalculoMora: capital × tasa × días / 36000 (año comercial), redondeado al centavo.
        // Con 100 días y unos USD 390 de capital, un año de 365 días daría un valor distinto.
        assertThat(fila.get("moraDevengada").decimalValue()).isEqualByComparingTo(
                capital.multiply(new BigDecimal("3")).multiply(new BigDecimal("100"))
                        .divide(new BigDecimal("36000"), 2, java.math.RoundingMode.HALF_UP));
        assertThat(fila.get("capitalVencido").decimalValue()).isEqualByComparingTo(capital);
        assertThat(cartera.get("totales").get("carteraVencida").decimalValue()).isEqualByComparingTo(capital);
        assertThat(consultar("/api/reportes/cartera-creditos?desde=" + HOY.minusDays(1) + "&hasta=" + HOY
                + "&estado=VIGENTE").get("creditos")).isEmpty();
        // Un corte anterior al desembolso no muestra el crédito.
        assertThat(consultar("/api/reportes/cartera-creditos?desde=" + HOY.minusDays(200) + "&hasta="
                + HOY.minusDays(1)).get("creditos")).isEmpty();
    }

    @Test
    void elHistorialYElResumenCuadranConLosSaldosReales() throws Exception {
        creditoVigente("1200");
        String periodo = YearMonth.now().toString();
        for (String cuerpo : new String[] {
                "{\"numeroCuenta\":\"APO-1\",\"monto\":50,\"concepto\":\"Aporte\",\"confirmar\":true,\"idTipoAportacion\":1,\"periodo\":\"" + periodo + "\"}",
                "{\"numeroCuenta\":\"APO-1\",\"monto\":30,\"concepto\":\"Aporte\",\"confirmar\":true,\"idTipoAportacion\":1,\"periodo\":\"" + periodo + "\"}"}) {
            enviar("/api/movimientos/aportaciones/depositos", cuerpo, 200);
        }
        enviar("/api/movimientos/aportaciones/retiros",
                "{\"numeroCuenta\":\"APO-1\",\"monto\":20,\"concepto\":\"Retiro\",\"confirmar\":true,\"idTipoAportacion\":1,\"periodo\":\"" + periodo + "\"}", 200);

        // Límite exacto: un movimiento a las 00:00:00 del primer día pertenece al período, no al saldo inicial.
        admin.update("""
                UPDATE movimiento SET fecha_hora = current_date
                WHERE id_cuenta = (SELECT id_cuenta FROM cuenta WHERE numero_cuenta = ?)
                """, AHORRO);
        JsonNode limite = consultar("/api/reportes/historial-ahorros?numeroCuenta=" + AHORRO
                + "&desde=" + HOY + "&hasta=" + HOY).get("cuentas").get(0);
        assertThat(limite.get("saldoInicial").decimalValue()).isEqualByComparingTo("0");
        assertThat(limite.get("movimientos")).hasSize(1);
        assertThat(limite.get("cuadraConSaldoActual").asBoolean()).isTrue();

        // El desembolso pasa a ayer (como propietario de la base) para tener un saldo anterior al período.
        admin.update("""
                UPDATE movimiento SET fecha_hora = fecha_hora - interval '1 day'
                WHERE id_cuenta = (SELECT id_cuenta FROM cuenta WHERE numero_cuenta = ?)
                """, AHORRO);

        JsonNode historial = consultar("/api/reportes/historial-ahorros?numeroCuenta=" + AHORRO
                + "&desde=" + HOY.minusDays(1) + "&hasta=" + HOY).get("cuentas").get(0);
        assertThat(historial.get("saldoInicial").decimalValue()).isEqualByComparingTo("0");
        assertThat(historial.get("totalIngresos").decimalValue()).isEqualByComparingTo("1200");
        assertThat(historial.get("saldoCorte").decimalValue()).isEqualByComparingTo("1200");
        assertThat(historial.get("cuadraConSaldoActual").asBoolean()).isTrue();
        assertThat(historial.get("movimientos")).hasSize(1);
        // saldoAntesDe: si el período empieza hoy, el desembolso de ayer es el saldo inicial.
        JsonNode hoy = consultar("/api/reportes/historial-ahorros?numeroCuenta=" + AHORRO
                + "&desde=" + HOY + "&hasta=" + HOY).get("cuentas").get(0);
        assertThat(hoy.get("saldoInicial").decimalValue()).isEqualByComparingTo("1200");
        assertThat(hoy.get("totalIngresos").decimalValue()).isEqualByComparingTo("0");
        assertThat(hoy.get("movimientos")).isEmpty();
        assertThat(hoy.get("cuadraConSaldoActual").asBoolean()).isTrue();

        JsonNode resumen = consultar("/api/reportes/resumen-aportaciones?cedula=" + CEDULA
                + "&desde=" + HOY + "&hasta=" + HOY).get("cuentas").get(0);
        JsonNode tipo = resumen.get("tipos").get(0);
        assertThat(tipo.get("tipo").asString()).isEqualTo("Ordinaria mensual");
        assertThat(tipo.get("aportado").decimalValue()).isEqualByComparingTo("80");
        assertThat(tipo.get("retirado").decimalValue()).isEqualByComparingTo("20");
        assertThat(resumen.get("saldoNeto").decimalValue()).isEqualByComparingTo("60");
        assertThat(resumen.get("cuadraConSaldoActual").asBoolean()).isTrue();
    }

    @Test
    void elRolDeLaAplicacionNoPuedeBorrarElHistorialDeCreditos() throws Exception {
        creditoVigente("500");

        // jdbc usa la conexión de la aplicación (operador_it); admin es el propietario de la base.
        for (String tabla : new String[] {"cuotaamortizacion", "credito", "solicitudcredito"}) {
            assertThatThrownBy(() -> jdbc.update("DELETE FROM " + tabla))
                    .as(tabla).isInstanceOf(DataAccessException.class)
                    .rootCause().hasMessageContaining("permission denied for table " + tabla);
        }
        assertThat(admin.queryForObject("SELECT count(*) FROM credito", Integer.class)).isEqualTo(1);
    }
}
