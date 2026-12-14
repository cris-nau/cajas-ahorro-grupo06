package com.grupo06.cajaahorro.repository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.grupo06.cajaahorro.dto.ConsultaSaldoRequest;
import com.grupo06.cajaahorro.dto.ConsultaSaldoResponse;
import com.grupo06.cajaahorro.dto.ConsultaSaldoResponse.MovimientoResumido;
import com.grupo06.cajaahorro.model.TipoMovimiento;

@Repository
public class ConsultaSaldoRepository {

    private final JdbcClient jdbc;

    public ConsultaSaldoRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Un solo SELECT mantiene el saldo y los movimientos en la misma instantánea. */
    public Optional<ConsultaSaldoResponse> consultar(Integer idSocio, ConsultaSaldoRequest req) {
        return jdbc.sql("""
                SELECT c.saldo, m.fecha_hora, m.tipo_movimiento, m.monto, m.saldo_posterior
                FROM cuenta c
                JOIN socio s ON s.id_socio = c.id_socio
                LEFT JOIN movimiento m ON m.id_cuenta = c.id_cuenta
                WHERE s.id_socio = :idSocio AND s.cedula = :cedula AND c.numero_cuenta = :numero
                ORDER BY m.fecha_hora DESC, m.id_movimiento DESC
                LIMIT 3
                """)
                .param("idSocio", idSocio)
                .param("cedula", req.cedula())
                .param("numero", req.numeroCuenta())
                .query(rs -> {
                    if (!rs.next()) {
                        return Optional.empty();
                    }
                    var saldo = rs.getBigDecimal("saldo");
                    var movimientos = new ArrayList<MovimientoResumido>(3);
                    do {
                        var fecha = rs.getObject("fecha_hora", LocalDateTime.class);
                        if (fecha != null) {
                            movimientos.add(new MovimientoResumido(fecha,
                                    TipoMovimiento.valueOf(rs.getString("tipo_movimiento")),
                                    rs.getBigDecimal("monto"), rs.getBigDecimal("saldo_posterior")));
                        }
                    } while (rs.next());
                    return Optional.of(new ConsultaSaldoResponse(saldo, movimientos));
                });
    }
}
