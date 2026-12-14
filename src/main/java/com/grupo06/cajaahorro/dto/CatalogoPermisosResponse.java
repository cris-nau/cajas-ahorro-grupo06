package com.grupo06.cajaahorro.dto;

import java.util.List;

import com.grupo06.cajaahorro.model.Accion;
import com.grupo06.cajaahorro.model.Modulo;

/** Módulos y acciones disponibles para armar la matriz de un perfil. */
public record CatalogoPermisosResponse(List<Modulo> modulos, List<Accion> acciones) {}
