package com.grupo06.cajaahorro.model;

/**
 * BLOQUEADO es un bloqueo manual del administrador. El bloqueo automático de 15 minutos por
 * intentos fallidos (RNF-SEG-01) se guarda aparte, en Usuario.bloqueadoHasta.
 */
public enum EstadoUsuario { ACTIVO, INACTIVO, BLOQUEADO }
