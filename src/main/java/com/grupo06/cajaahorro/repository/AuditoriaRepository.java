package com.grupo06.cajaahorro.repository;

import java.time.LocalDateTime;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class AuditoriaRepository {

    private final JdbcClient jdbc;

    public void insertar(Integer usuario, LocalDateTime fecha, String modulo, String accion,
                         String entidad, Long registro, String previo, String nuevo) {
        jdbc.sql("""
                INSERT INTO bitacoraauditoria
                    (id_usuario, fecha_hora, modulo, accion, entidad_afectada, id_registro_afectado,
                     valor_previo, valor_nuevo)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """).params(usuario, fecha, modulo, accion, entidad, registro, previo, nuevo).update();
    }
}
