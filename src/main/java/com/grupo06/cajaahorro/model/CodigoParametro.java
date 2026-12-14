package com.grupo06.cajaahorro.model;

import java.math.BigDecimal;

/**
 * Parámetros generales de RF-004. Cada uno define su unidad y su rango válido. Otros módulos los
 * leen con ParametroService.valorVigente(codigo, fecha), nunca con valores fijos en el código (AD-05).
 */
public enum CodigoParametro {
    TASA_ACTIVA("Tasa de interés activa anual de créditos", Unidad.PORCENTAJE, false),
    TASA_PASIVA("Tasa de interés pasiva anual de ahorros", Unidad.PORCENTAJE, true),
    TASA_MORA("Tasa de interés por mora anual", Unidad.PORCENTAJE, true),
    MONTO_MINIMO_APERTURA_AHORRO("Monto mínimo de apertura de cuenta de ahorro", Unidad.USD, true),
    MONTO_MAXIMO_CREDITO("Monto máximo de un crédito", Unidad.USD, false),
    PLAZO_MAXIMO_CREDITO("Plazo máximo de un crédito", Unidad.MESES, false),
    LIMITE_DIARIO_RETIRO("Límite diario de retiro en ventanilla", Unidad.USD, false);

    public enum Unidad { PORCENTAJE, USD, MESES }

    private static final BigDecimal CIEN = new BigDecimal("100");
    private static final BigDecimal MAX_MESES = new BigDecimal("360");

    private final String nombre;
    private final Unidad unidad;
    private final boolean admiteCero;

    CodigoParametro(String nombre, Unidad unidad, boolean admiteCero) {
        this.nombre = nombre;
        this.unidad = unidad;
        this.admiteCero = admiteCero;
    }

    public String getNombre() {
        return nombre;
    }

    public Unidad getUnidad() {
        return unidad;
    }

    /** Devuelve el motivo por el que el valor no sirve, o null si es válido. */
    public String validar(BigDecimal valor) {
        int signo = valor.signum();
        if (signo < 0 || (signo == 0 && !admiteCero)) {
            return admiteCero ? "El valor no puede ser negativo" : "El valor debe ser mayor que cero";
        }
        return switch (unidad) {
            case PORCENTAJE -> valor.compareTo(CIEN) > 0 ? "Una tasa no puede superar el 100 %" : null;
            case USD -> valor.stripTrailingZeros().scale() > 2 ? "Un monto en USD admite hasta 2 decimales" : null;
            case MESES -> valor.stripTrailingZeros().scale() > 0 ? "El plazo debe ser un número entero de meses"
                    : valor.compareTo(MAX_MESES) > 0 ? "El plazo no puede superar 360 meses" : null;
        };
    }
}
