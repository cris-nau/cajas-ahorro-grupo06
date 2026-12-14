package com.grupo06.cajaahorro.model;

public enum Periodicidad {
    UNICA, MENSUAL, TRIMESTRAL, SEMESTRAL, ANUAL, EVENTUAL;

    public boolean esPeriodica() {
        return this != UNICA && this != EVENTUAL;
    }
}
