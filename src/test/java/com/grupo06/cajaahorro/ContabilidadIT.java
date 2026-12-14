package com.grupo06.cajaahorro;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

class ContabilidadIT extends BaseFinancieraIT {

    private static final String ASIENTOS = "/api/contabilidad/asientos";
    private static final String CIERRE = "/api/contabilidad/cierre-diario";
    private static final String DIA = "{\"fecha\":\"2020-01-01\"}";
    private static final String INGRESO = """
            {"fecha":"2020-01-01","glosa":"Ingreso de prueba","referencia":"IT-19","lineas":[
              {"idCuentaContable":1,"debe":100.05,"haber":0},
              {"idCuentaContable":2,"debe":0,"haber":100.05}]}
            """;

    @Test
    void registraIngresoRevierteUnaVezYProtegeElCierre() throws Exception {
        prepararDatos();
        autorizarTodo();

        assertThat(post(ASIENTOS, INGRESO.replace("Contable\":1", "Contable\":1.9")).statusCode()).isEqualTo(400);
        assertThat(post(ASIENTOS, INGRESO).statusCode()).isEqualTo(201);
        Long id = jdbc.queryForObject("SELECT id_asiento FROM asientocontable WHERE referencia='IT-19'", Long.class);
        comprobarReversoConcurrente(id);
        comprobarCierreUnico();
        comprobarBloqueoPorDescuadre();
    }

    private void comprobarReversoConcurrente(Long id) throws Exception {
        var original = jdbc.queryForMap("SELECT * FROM asientocontable WHERE id_asiento=?", id);
        String detalle = "SELECT * FROM detalleasiento WHERE id_asiento=? ORDER BY linea";
        var lineas = jdbc.queryForList(detalle, id);

        var inicio = new CyclicBarrier(2);
        Callable<Integer> reversar = () -> {
            inicio.await(10, TimeUnit.SECONDS);
            return post(ASIENTOS + "/" + id + "/reverso", "").statusCode();
        };
        try (var ejecutor = Executors.newFixedThreadPool(2)) {
            var solicitudes = ejecutor.invokeAll(List.of(reversar, reversar), 30, TimeUnit.SECONDS);
            assertThat(List.of(solicitudes.getFirst().get(), solicitudes.getLast().get()))
                    .containsExactlyInAnyOrder(201, 409);
        }

        assertThat(jdbc.queryForMap("SELECT * FROM asientocontable WHERE id_asiento=?", id)).isEqualTo(original);
        assertThat(jdbc.queryForList(detalle, id)).isEqualTo(lineas);
        Long reverso = jdbc.queryForObject("""
                SELECT id_asiento FROM asientocontable WHERE id_asiento_reversado=? AND tipo_asiento='REVERSO'
                """, Long.class, id);
        assertThat(jdbc.queryForList(detalle, reverso)).hasSize(2);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM detalleasiento a JOIN detalleasiento r USING (linea, id_cuenta_contable)
                WHERE a.id_asiento=? AND r.id_asiento=? AND a.debe=r.haber AND a.haber=r.debe
                """, Integer.class, id, reverso)).isEqualTo(2);
    }

    private void comprobarCierreUnico() throws Exception {
        HttpResponse<String> cierre = post(CIERRE, DIA);
        assertThat(cierre.statusCode()).isEqualTo(200);
        assertThat(cierre.body()).contains("2020-01-01", "100.05");
        assertThat(post(CIERRE, DIA).statusCode()).isEqualTo(409);
        assertThat(post(ASIENTOS, INGRESO).statusCode()).isEqualTo(409);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM asientocontable", Integer.class)).isEqualTo(2);
    }

    private void comprobarBloqueoPorDescuadre() throws Exception {
        // Un asiento externo con ambas líneas válidas para el CHECK del DDL pero con un centavo de diferencia.
        Long id = admin.queryForObject("""
                INSERT INTO asientocontable (id_asiento, id_usuario, numero_asiento, fecha_hora, glosa, tipo_asiento)
                SELECT n, 1, n, '2020-01-02', 'Descuadre simulado', 'ADMINISTRATIVO'
                FROM nextval(pg_get_serial_sequence('asientocontable','id_asiento')) AS s(n) RETURNING id_asiento
                """, Long.class);
        admin.update("""
                INSERT INTO detalleasiento (id_asiento, id_cuenta_contable, linea, debe, haber)
                VALUES (?, 1, 1, 1.01, 0), (?, 2, 2, 0, 1)
                """, id, id);
        var bloqueado = post(CIERRE, "{\"fecha\":\"2020-01-02\"}");
        assertThat(bloqueado.statusCode()).isEqualTo(409);
        assertThat(bloqueado.body()).contains("descuadre");
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM bitacoraauditoria WHERE modulo='CONTABILIDAD' AND accion='CIERRE_DIARIO'
                """, Integer.class)).isEqualTo(1);
    }
}
