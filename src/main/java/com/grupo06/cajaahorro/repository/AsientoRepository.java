package com.grupo06.cajaahorro.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.grupo06.cajaahorro.model.AsientoContable;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;

/** El agregado contable solo admite lectura e inserción. */
@Repository
@RequiredArgsConstructor
public class AsientoRepository {

    private final EntityManager entityManager;
    private final JdbcClient jdbc;

    /** Reserva una vez el BIGSERIAL del DDL para usarlo como id y número de asiento. */
    public Long siguienteNumero() {
        return jdbc.sql("SELECT nextval(pg_get_serial_sequence('asientocontable', 'id_asiento'))")
                .query(Long.class).single();
    }

    public void insertar(AsientoContable asiento) {
        entityManager.persist(asiento);
        entityManager.flush();
    }

    public boolean cuentasActivas(Set<Integer> ids) {
        return jdbc.sql("""
                SELECT id_cuenta_contable FROM plancuentas
                WHERE id_cuenta_contable IN (:ids) AND estado = 'ACTIVO'
                ORDER BY id_cuenta_contable FOR SHARE
                """).param("ids", ids).query(Integer.class).list().size() == ids.size();
    }

    public Optional<AsientoContable> buscarParaReverso(Long id) {
        // El rol de aplicación no tiene UPDATE sobre asientos, necesario para SELECT FOR UPDATE.
        jdbc.sql("SELECT pg_advisory_xact_lock(?)").param(id).query((rs, fila) -> true).single();
        return Optional.ofNullable(entityManager.find(AsientoContable.class, id));
    }

    public boolean tieneReverso(Long id) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM asientocontable WHERE id_asiento_reversado = ?)")
                .param(id).query(Boolean.class).single();
    }

    /** Los asientos comparten el bloqueo del día. El cierre espera a todos y lo obtiene en exclusiva. */
    public boolean diaCerrado(LocalDate fecha, boolean paraCierre) {
        String sql = paraCierre
                ? "SELECT pg_advisory_xact_lock(hashtext('cierre_diario'), CAST(? AS integer))"
                : "SELECT pg_advisory_xact_lock_shared(hashtext('cierre_diario'), CAST(? AS integer))";
        jdbc.sql(sql).param(fecha.toEpochDay()).query((rs, fila) -> true).single();

        // Otra sentencia para leer los cierres confirmados durante la espera en READ COMMITTED.
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM bitacoraauditoria
                    WHERE modulo = 'CONTABILIDAD' AND accion = 'CIERRE_DIARIO' AND id_registro_afectado = ?)
                """).param(fecha.toEpochDay()).query(Boolean.class).single();
    }

    public record Cuadre(BigDecimal debe, BigDecimal haber, boolean asientosValidos) {}

    public Cuadre totales(LocalDate fecha) {
        return jdbc.sql("""
                SELECT coalesce(sum(debe), 0.00), coalesce(sum(haber), 0.00),
                       coalesce(bool_and(lineas >= 2 AND debe = haber AND debe > 0), true)
                FROM (
                    SELECT count(d.id_detalle) AS lineas, sum(d.debe) AS debe, sum(d.haber) AS haber
                    FROM asientocontable a LEFT JOIN detalleasiento d ON d.id_asiento = a.id_asiento
                    WHERE a.fecha_hora >= ? AND a.fecha_hora < ?
                    GROUP BY a.id_asiento
                ) por_asiento
                """).param(fecha.atStartOfDay()).param(fecha.plusDays(1).atStartOfDay())
                .query((rs, fila) -> new Cuadre(rs.getBigDecimal(1), rs.getBigDecimal(2), rs.getBoolean(3)))
                .single();
    }
}
