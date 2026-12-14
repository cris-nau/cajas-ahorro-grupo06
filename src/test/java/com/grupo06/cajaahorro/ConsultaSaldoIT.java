package com.grupo06.cajaahorro;

import static com.grupo06.cajaahorro.service.AccionFinanciera.CONSULTAR_SALDO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;

import com.grupo06.cajaahorro.service.SeguridadFinanciera.Identidad;

class ConsultaSaldoIT extends BaseFinancieraIT {

    private static final String RUTA = "/api/consulta/saldo";
    private static final String CONSULTA = """
            {"cedula":"0100000009","numeroCuenta":"AHO-2026-000001"}
            """;

    @Test
    void soloElTitularConsultaHastaTresMovimientosYLaPeticionOnceSeRechaza() throws Exception {
        prepararDatos();
        admin.update("""
                INSERT INTO socio(id_socio, cedula, nombres, apellidos, fecha_nacimiento, direccion, telefono,
                                  correo, estado, fecha_registro)
                VALUES (10002, '0100000017', 'Otro', 'Socio', '1999-01-01', 'Prueba', '0000000',
                        'otro@example.invalid', 'ACTIVO', now())
                """);
        admin.update("""
                INSERT INTO cuenta(id_cuenta, id_socio, numero_cuenta, tipo_cuenta, fecha_apertura,
                                   saldo, saldo_pignorado, estado)
                VALUES (10002, 10002, 'AHO-AJENA', 'AHORRO_VISTA', current_date, 77.11, 0, 'ACTIVA')
                """);
        when(seguridad.actual()).thenReturn(Optional.empty());
        verificarError(401, CONSULTA);
        when(seguridad.actual()).thenReturn(Optional.of(new Identidad(null, 1, "0100000009", Set.of())));
        verificarError(403, CONSULTA);
        when(seguridad.actual()).thenReturn(Optional.of(new Identidad(null, 1, "0100000009", Set.of(CONSULTAR_SALDO))));
        verificarError(403, CONSULTA.replace("0100000009", "0100000017"));
        verificarError(404, CONSULTA.replace("AHO-2026-000001", "AHO-AJENA"));
        verificarError(400, CONSULTA.replace("0100000009", "ABC"));
        when(seguridad.actual()).thenReturn(Optional.of(new Identidad(null, 10002, "0100000009", Set.of(CONSULTAR_SALDO))));
        verificarError(404, CONSULTA);

        when(seguridad.actual()).thenReturn(Optional.of(new Identidad(null, 1, "0100000009", Set.of(CONSULTAR_SALDO))));
        verificarSaldo(500, "[]");
        // Los ids no siguen el orden de las fechas. Solo deben desempatar los dos últimos registros.
        deposito(10005, 1, 501, 1);
        verificarSaldo(501, """
                [{"fechaHora":"2026-12-01T09:00:01","tipo":"DEPOSITO","monto":1,"saldoPosterior":501}]
                """);
        deposito(10004, 2, 503, 2);
        verificarSaldo(503, """
                [{"fechaHora":"2026-12-01T09:00:02","tipo":"DEPOSITO","monto":2,"saldoPosterior":503},
                 {"fechaHora":"2026-12-01T09:00:01","tipo":"DEPOSITO","monto":1,"saldoPosterior":501}]
                """);
        deposito(10003, 3, 506, 3);
        deposito(10001, 4, 510, 4);
        deposito(10002, 5, 515, 4);
        verificarSaldo(515, """
                [{"fechaHora":"2026-12-01T09:00:04","tipo":"DEPOSITO","monto":5,"saldoPosterior":515},
                 {"fechaHora":"2026-12-01T09:00:04","tipo":"DEPOSITO","monto":4,"saldoPosterior":510},
                 {"fechaHora":"2026-12-01T09:00:03","tipo":"DEPOSITO","monto":3,"saldoPosterior":506}]
                """);
        verificarError(429, CONSULTA);
    }

    private void verificarError(int estado, String solicitud) throws Exception {
        var respuesta = post(RUTA, solicitud);
        assertThat(respuesta.statusCode()).as(respuesta.body()).isEqualTo(estado);
        assertThat(respuesta.body()).doesNotContain("saldo", "movimientos", "0100000009", "0100000017", "AHO-", "77.11", "trace");
    }

    private void verificarSaldo(int saldo, String movimientos) throws Exception {
        var respuesta = post(RUTA, CONSULTA);
        assertThat(respuesta.statusCode()).as(respuesta.body()).isEqualTo(200);
        assertThat(respuesta.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(respuesta.body()).containsPattern("\"saldo\"\\s*:\\s*" + saldo + "\\.00\\b");
        String esperado = "{\"saldo\":" + saldo + ",\"movimientos\":" + movimientos + "}";
        JSONAssert.assertEquals(esperado, respuesta.body(), JSONCompareMode.STRICT);
    }

    private void deposito(long id, int monto, int saldo, int segundo) {
        var fecha = LocalDateTime.of(2026, 12, 1, 9, 0, segundo);
        admin.update("""
                INSERT INTO asientocontable(id_asiento, id_usuario, numero_asiento, fecha_hora, glosa, tipo_asiento)
                VALUES (?, 1, ?, ?, 'Prueba de consulta', 'AUTOMATICO')
                """, id, id, fecha);
        admin.update("""
                INSERT INTO detalleasiento(id_asiento, id_cuenta_contable, linea, debe, haber)
                VALUES (?, 1, 1, ?, 0), (?, 2, 2, 0, ?)
                """, id, monto, id, monto);
        admin.update("""
                INSERT INTO movimiento(id_movimiento, id_cuenta, id_usuario, id_asiento, numero_comprobante,
                                       tipo_movimiento, fecha_hora, monto, saldo_posterior)
                VALUES (?, 1, 1, ?, ?, 'DEPOSITO', ?, ?, ?)
                """, id, id, "TEST-" + id, fecha, monto, saldo);
        admin.update("UPDATE cuenta SET saldo = ? WHERE id_cuenta = 1", saldo);
    }
}
