package com.grupo06.cajaahorro.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.grupo06.cajaahorro.model.TipoCuenta;

import lombok.RequiredArgsConstructor;

/**
 * Lecturas de los reportes RF-021 y RF-022 con SQL parametrizado (solo SELECT). Los saldos
 * históricos salen de los movimientos registrados; la cartera se reconstruye a la fecha de corte.
 */
@Repository
@RequiredArgsConstructor
public class ReporteRepository {

    private final JdbcClient jdbc;

    public record CuentaReporte(Integer idCuenta, String numeroCuenta, String cedula, String socio, BigDecimal saldoActual) {}

    public record FilaMovimiento(String comprobante, LocalDateTime fechaHora, String tipo, BigDecimal monto,
                                 BigDecimal saldoPosterior, String concepto) {}

    public record FilaAportacion(Integer idTipoAportacion, String tipo, BigDecimal saldoInicial, BigDecimal aportado,
                                 BigDecimal retirado) {}

    public record FilaCartera(String numeroCredito, String cedula, String socio, BigDecimal montoOtorgado,
                              BigDecimal tasaInteres, LocalDate fechaDesembolso, int cuotasPagadas,
                              int cuotasPendientes, BigDecimal capitalPendiente, BigDecimal interesesPendientes,
                              BigDecimal totalCuotasPendientes, int cuotasVencidas, BigDecimal capitalVencido,
                              int diasMora, BigDecimal moraDevengada, String estado) {}

    /** Cuentas del tipo pedido, por número de cuenta, por cédula del socio o por ambos. */
    public List<CuentaReporte> cuentas(TipoCuenta tipo, String numeroCuenta, String cedula) {
        return jdbc.sql("""
                SELECT c.id_cuenta, c.numero_cuenta, s.cedula, s.nombres || ' ' || s.apellidos, c.saldo
                FROM cuenta c JOIN socio s ON s.id_socio = c.id_socio
                WHERE c.tipo_cuenta = :tipo
                  AND (CAST(:numero AS varchar) IS NULL OR c.numero_cuenta = :numero)
                  AND (CAST(:cedula AS varchar) IS NULL OR s.cedula = :cedula)
                ORDER BY c.id_cuenta
                """).param("tipo", tipo.name()).param("numero", numeroCuenta).param("cedula", cedula)
                .query((rs, n) -> new CuentaReporte(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getBigDecimal(5))).list();
    }

    /** Saldo histórico al inicio del período: saldo posterior del último movimiento anterior. */
    public Optional<BigDecimal> saldoAntesDe(Integer idCuenta, LocalDateTime desde) {
        return jdbc.sql("""
                SELECT saldo_posterior FROM movimiento WHERE id_cuenta = ? AND fecha_hora < ?
                ORDER BY fecha_hora DESC, id_movimiento DESC LIMIT 1
                """).param(idCuenta).param(desde).query(BigDecimal.class).optional();
    }

    public List<FilaMovimiento> movimientos(Integer idCuenta, LocalDateTime desde, LocalDateTime hasta) {
        return jdbc.sql("""
                SELECT numero_comprobante, fecha_hora, tipo_movimiento, monto, saldo_posterior, concepto
                FROM movimiento WHERE id_cuenta = ? AND fecha_hora >= ? AND fecha_hora < ?
                ORDER BY fecha_hora, id_movimiento
                """).param(idCuenta).param(desde).param(hasta)
                .query((rs, n) -> new FilaMovimiento(rs.getString(1), rs.getTimestamp(2).toLocalDateTime(),
                        rs.getString(3), rs.getBigDecimal(4), rs.getBigDecimal(5), rs.getString(6))).list();
    }

    /** RF-021 (b): por tipo de aportación, saldo antes del período, aportado y retirado en el período. */
    public List<FilaAportacion> aportaciones(Integer idCuenta, LocalDateTime desde, LocalDateTime hasta,
                                             Integer idTipo) {
        return jdbc.sql("""
                SELECT m.id_tipo_aportacion, coalesce(t.nombre, 'Sin tipo de aportación'),
                       coalesce(sum(CASE m.tipo_movimiento WHEN 'DEPOSITO' THEN m.monto ELSE -m.monto END)
                                FILTER (WHERE m.fecha_hora < :desde), 0),
                       coalesce(sum(m.monto) FILTER (WHERE m.fecha_hora >= :desde AND m.tipo_movimiento = 'DEPOSITO'), 0),
                       coalesce(sum(m.monto) FILTER (WHERE m.fecha_hora >= :desde AND m.tipo_movimiento = 'RETIRO'), 0)
                FROM movimiento m LEFT JOIN tipoaportacion t ON t.id_tipo_aportacion = m.id_tipo_aportacion
                WHERE m.id_cuenta = :cuenta AND m.fecha_hora < :hasta
                  AND (CAST(:tipo AS integer) IS NULL OR m.id_tipo_aportacion = :tipo)
                GROUP BY m.id_tipo_aportacion, t.nombre
                ORDER BY t.nombre NULLS LAST, m.id_tipo_aportacion
                """).param("cuenta", idCuenta).param("desde", desde).param("hasta", hasta).param("tipo", idTipo)
                .query((rs, n) -> new FilaAportacion((Integer) rs.getObject(1), rs.getString(2), rs.getBigDecimal(3),
                        rs.getBigDecimal(4), rs.getBigDecimal(5))).list();
    }

    /**
     * RF-022: créditos desembolsados en el rango, reconstruidos a la fecha de corte. Una cuota cuenta
     * como pagada si se pagó hasta el corte. La mora devengada usa la tasa de mora vigente al corte,
     * año de 360 días y redondeo al centavo por cuota (misma fórmula que CalculoMora).
     */
    public List<FilaCartera> cartera(LocalDate desde, LocalDate corte, String cedula, String estado,
                                     BigDecimal tasaMora) {
        return jdbc.sql("""
                WITH cuotas AS (
                    SELECT q.*, (q.estado = 'PAGADA' AND q.fecha_pago <= :corte) AS pagada,
                           (q.fecha_vencimiento < :corte) AS atrasada
                    FROM cuotaamortizacion q
                ), base AS (
                    SELECT c.numero_credito, s.cedula, s.nombres || ' ' || s.apellidos AS socio, c.monto_aprobado,
                           c.tasa_interes, c.fecha_desembolso,
                           count(q.id_cuota) FILTER (WHERE q.pagada) AS pagadas,
                           count(q.id_cuota) FILTER (WHERE NOT q.pagada) AS pendientes,
                           coalesce(sum(q.capital) FILTER (WHERE NOT q.pagada), 0) AS capital_pend,
                           coalesce(sum(q.interes) FILTER (WHERE NOT q.pagada), 0) AS interes_pend,
                           coalesce(sum(q.total_cuota) FILTER (WHERE NOT q.pagada), 0) AS total_pend,
                           count(q.id_cuota) FILTER (WHERE NOT q.pagada AND q.atrasada) AS vencidas,
                           coalesce(sum(q.capital) FILTER (WHERE NOT q.pagada AND q.atrasada), 0) AS capital_vencido,
                           coalesce(max(:corte - q.fecha_vencimiento) FILTER (WHERE NOT q.pagada AND q.atrasada), 0)
                               AS dias_mora,
                           coalesce(sum(round(q.capital * :tasa * (:corte - q.fecha_vencimiento) / 36000, 2))
                               FILTER (WHERE NOT q.pagada AND q.atrasada), 0) AS mora
                    FROM credito c
                    JOIN solicitudcredito so ON so.id_solicitud = c.id_solicitud
                    JOIN socio s ON s.id_socio = so.id_socio
                    LEFT JOIN cuotas q ON q.id_credito = c.id_credito
                    WHERE c.estado IN ('VIGENTE', 'VENCIDO', 'CANCELADO')
                      AND c.fecha_desembolso >= :desde AND c.fecha_desembolso <= :corte
                      AND (CAST(:cedula AS varchar) IS NULL OR s.cedula = :cedula)
                    GROUP BY c.id_credito, s.id_socio
                ), cartera AS (
                    SELECT base.*, CASE WHEN pendientes = 0 THEN 'CANCELADO'
                                        WHEN vencidas > 0 THEN 'VENCIDO' ELSE 'VIGENTE' END AS estado_corte
                    FROM base
                )
                SELECT * FROM cartera
                WHERE CAST(:estado AS varchar) IS NULL OR estado_corte = :estado
                ORDER BY numero_credito
                """).param("desde", desde).param("corte", corte).param("cedula", cedula).param("estado", estado)
                .param("tasa", tasaMora)
                .query((rs, n) -> new FilaCartera(rs.getString("numero_credito"), rs.getString("cedula"),
                        rs.getString("socio"), rs.getBigDecimal("monto_aprobado"), rs.getBigDecimal("tasa_interes"),
                        rs.getDate("fecha_desembolso").toLocalDate(), rs.getInt("pagadas"), rs.getInt("pendientes"),
                        rs.getBigDecimal("capital_pend"), rs.getBigDecimal("interes_pend"),
                        rs.getBigDecimal("total_pend"), rs.getInt("vencidas"), rs.getBigDecimal("capital_vencido"),
                        rs.getInt("dias_mora"), rs.getBigDecimal("mora"), rs.getString("estado_corte"))).list();
    }
}
