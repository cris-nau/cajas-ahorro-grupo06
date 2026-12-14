package com.grupo06.cajaahorro.model;

/**
 * Naturaleza contable (CHECK del DDL). El dígito es el grupo del Catálogo Único de Cuentas
 * de la SEPS (RD-06): 1 Activo, 2 Pasivo, 3 Patrimonio, 4 Gastos, 5 Ingresos.
 */
public enum Naturaleza {
    ACTIVO('1'), PASIVO('2'), PATRIMONIO('3'), EGRESO('4'), INGRESO('5');

    private final char digitoCuc;

    Naturaleza(char digitoCuc) {
        this.digitoCuc = digitoCuc;
    }

    public char getDigitoCuc() {
        return digitoCuc;
    }
}
