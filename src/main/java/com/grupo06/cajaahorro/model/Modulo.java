package com.grupo06.cajaahorro.model;

/**
 * Módulos sobre los que se asignan permisos (RF-002, AD-04). Configuración se divide en
 * cuatro módulos para que el Contador gestione el plan de cuentas sin tocar usuarios ni parámetros.
 */
public enum Modulo {
    USUARIOS,
    PARAMETROS,
    PLAN_CUENTAS,
    TIPOS_APORTACION,
    SOCIOS,
    MOVIMIENTOS,
    CREDITOS,
    CONTABILIDAD,
    REPORTES;

    /** Permiso en formato MODULO:ACCION, que es como se guarda en Perfil.permisos y viaja en el token. */
    public String permiso(Accion accion) {
        return name() + ":" + accion.name();
    }
}
