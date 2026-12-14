package com.grupo06.cajaahorro.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.grupo06.cajaahorro.model.Movimiento;
import com.grupo06.cajaahorro.model.Socio;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class MovimientoRepository {

    private final EntityManager em;
    private final JdbcClient jdbc;

    public Socio bloquearSocio(Integer id) {
        return em.find(Socio.class, id, LockModeType.PESSIMISTIC_READ);
    }

    public Long reservarNumero() {
        return jdbc.sql("SELECT nextval(pg_get_serial_sequence('movimiento','id_movimiento'))")
                .query(Long.class).single();
    }

    public void insertar(Movimiento movimiento) {
        em.persist(movimiento);
        em.flush();
    }

    public Optional<Movimiento> buscarComprobante(String numero) {
        return Optional.ofNullable(em.createQuery("""
                select m from Movimiento m join fetch m.cuenta join fetch m.asiento
                where m.numeroComprobante = :numero
                """, Movimiento.class).setParameter("numero", numero).getSingleResultOrNull());
    }

    public BigDecimal retiradoEnElDia(Integer cuenta, LocalDate dia) {
        return jdbc.sql("""
                SELECT coalesce(sum(monto), 0) FROM movimiento
                WHERE id_cuenta = ? AND tipo_movimiento = 'RETIRO' AND fecha_hora >= ? AND fecha_hora < ?
                """).params(cuenta, dia.atStartOfDay(), dia.plusDays(1).atStartOfDay())
                .query(BigDecimal.class).single();
    }

    public BigDecimal saldoDelTipo(Integer cuenta, Integer tipo) {
        return jdbc.sql("""
                SELECT coalesce(sum(CASE tipo_movimiento WHEN 'DEPOSITO' THEN monto ELSE -monto END), 0)
                FROM movimiento WHERE id_cuenta = ? AND id_tipo_aportacion = ?
                """).params(cuenta, tipo).query(BigDecimal.class).single();
    }
}
