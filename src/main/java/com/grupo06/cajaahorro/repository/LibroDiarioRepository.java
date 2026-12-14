package com.grupo06.cajaahorro.repository;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.grupo06.cajaahorro.dto.FiltroLibroDiario;
import com.grupo06.cajaahorro.dto.LibroDiarioResponse.Linea;

@Repository
public class LibroDiarioRepository {
    private final JdbcClient jdbc;

    public LibroDiarioRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<Linea> consultar(FiltroLibroDiario filtro) {
        return jdbc.sql("""
                SELECT a.numero_asiento, a.fecha_hora, COALESCE(m.tipo_movimiento, a.tipo_asiento) AS tipo,
                       a.glosa, p.codigo, p.nombre, d.debe, d.haber
                  FROM asientocontable a
                  JOIN detalleasiento d ON d.id_asiento = a.id_asiento
                  JOIN plancuentas p ON p.id_cuenta_contable = d.id_cuenta_contable
                  LEFT JOIN movimiento m ON m.id_asiento = a.id_asiento
                 WHERE a.fecha_hora >= :inicio AND a.fecha_hora < :fin
                   AND (CAST(:cuenta AS integer) IS NULL OR d.id_cuenta_contable = :cuenta)
                   AND (CAST(:tipo AS varchar) IS NULL OR a.tipo_asiento = :tipo OR m.tipo_movimiento = :tipo)
                 ORDER BY a.fecha_hora, a.numero_asiento, d.linea
                """)
                .param("inicio", filtro.desde().atStartOfDay())
                .param("fin", filtro.hasta().plusDays(1).atStartOfDay())
                .param("cuenta", filtro.idCuentaContable())
                .param("tipo", filtro.tipo() == null ? null : filtro.tipo().name())
                .query(Linea.class).list();
    }
}
