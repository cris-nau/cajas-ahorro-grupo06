-- psql -v rol=nombre_del_rol -f db/seguridad/rol_creditos.sql
-- Permisos del Módulo 4 (Créditos) para el mismo rol de aplicación de rol_financiero.sql.
-- Ejecutar como propietario después de rol_financiero.sql.
-- Solicitudes, créditos y cuotas cambian de estado (Figura 5 del SDD), por eso tienen UPDATE;
-- no se concede DELETE: el historial de créditos se conserva.
GRANT SELECT, INSERT, UPDATE ON solicitudcredito, credito, cuotaamortizacion TO :"rol";
GRANT USAGE ON SEQUENCE solicitudcredito_id_solicitud_seq, credito_id_credito_seq,
    cuotaamortizacion_id_cuota_seq TO :"rol";
REVOKE DELETE, TRUNCATE ON solicitudcredito, credito, cuotaamortizacion FROM :"rol";
