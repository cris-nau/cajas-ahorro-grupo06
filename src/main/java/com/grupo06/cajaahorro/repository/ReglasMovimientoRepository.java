package com.grupo06.cajaahorro.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

/** Lecturas del DDL compartido hasta disponer de los servicios RF-004/007 y M4. */
@Repository
@RequiredArgsConstructor
public class ReglasMovimientoRepository {

    private final JdbcClient jdbc;

    public record ReglaAporte(Integer cuentaContable, BigDecimal minimo, boolean fijo,
                               boolean permiteRetiro, boolean activo) {}

    public Optional<ReglaAporte> tipo(Integer id) {
        return jdbc.sql("""
                SELECT id_cuenta_contable, monto_minimo, es_monto_fijo, permite_retiro, estado = 'ACTIVO'
                FROM tipoaportacion WHERE id_tipo_aportacion = ? FOR SHARE
                """).param(id).query((rs, fila) -> new ReglaAporte(rs.getInt(1), rs.getBigDecimal(2),
                        rs.getBoolean(3), rs.getBoolean(4), rs.getBoolean(5))).optional();
    }

    public Optional<BigDecimal> limite(String codigo, LocalDate dia) {
        return jdbc.sql("""
                SELECT valor FROM parametro WHERE codigo = ? AND fecha_vigencia <= ?
                ORDER BY fecha_vigencia DESC LIMIT 1
                """).params(codigo, dia).query(BigDecimal.class).optional();
    }

    public boolean garantizaCredito(Integer cuenta) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM solicitudcredito s JOIN credito c USING (id_solicitud)
                    WHERE s.id_cuenta_garantia = ? AND c.estado IN ('VIGENTE', 'VENCIDO'))
                """).param(cuenta).query(Boolean.class).single();
    }
}
