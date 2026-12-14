-- psql -v rol=nombre_del_rol -f db/seguridad/rol_financiero.sql
-- Ejecutar como propietario en una base preparada. El rol debe ser independiente,
-- sin herencia de permisos privilegiados ni propiedad sobre las tablas.
GRANT USAGE ON SCHEMA public TO :"rol";
GRANT SELECT ON cuenta, socio, plancuentas, parametro, tipoaportacion,
    solicitudcredito, credito TO :"rol";
-- PostgreSQL exige UPDATE en alguna columna para FOR SHARE.
GRANT UPDATE (estado) ON socio, plancuentas, tipoaportacion TO :"rol";
GRANT UPDATE ON cuenta TO :"rol";
GRANT SELECT, INSERT ON movimiento, asientocontable, detalleasiento, bitacoraauditoria TO :"rol";
GRANT USAGE ON SEQUENCE movimiento_id_movimiento_seq, asientocontable_id_asiento_seq,
    detalleasiento_id_detalle_seq, bitacoraauditoria_id_bitacora_seq TO :"rol";
REVOKE UPDATE, DELETE, TRUNCATE ON movimiento, asientocontable, detalleasiento, bitacoraauditoria FROM :"rol";
