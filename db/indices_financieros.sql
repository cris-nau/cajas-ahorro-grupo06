-- RF-012, RF-019 y RF-020. Aplicar después del DDL en bases existentes.
CREATE INDEX IF NOT EXISTS ix_movimiento_cuenta_fecha
    ON movimiento (id_cuenta, fecha_hora DESC, id_movimiento DESC);
CREATE INDEX IF NOT EXISTS ix_asiento_fecha
    ON asientocontable (fecha_hora, numero_asiento);
CREATE UNIQUE INDEX IF NOT EXISTS uq_cierre_diario
    ON bitacoraauditoria (id_registro_afectado)
    WHERE modulo = 'CONTABILIDAD' AND accion = 'CIERRE_DIARIO';
