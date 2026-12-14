package com.grupo06.cajaahorro.config;

import static com.grupo06.cajaahorro.model.Accion.*;
import static com.grupo06.cajaahorro.model.Modulo.*;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.grupo06.cajaahorro.model.Accion;
import com.grupo06.cajaahorro.model.Modulo;

/**
 * Perfiles base de la SRS (sección 2.3) con su matriz inicial de permisos. Solo se usan para
 * cargar la base vacía: después el administrador los edita desde /api/perfiles.
 * Solo el Comité tiene CREDITOS:APROBAR y el Cajero no tiene permisos de Configuración (RNF-SEG-02).
 */
public final class PerfilesBase {

    public static final String ADMINISTRADOR = "ADMINISTRADOR";
    public static final String CAJERO = "CAJERO";
    public static final String COMITE_CREDITO = "COMITE_CREDITO";
    public static final String CONTADOR = "CONTADOR";
    public static final String GERENCIA = "GERENCIA";

    public record Definicion(String nombre, String descripcion, Map<Modulo, Set<Accion>> permisos) {}

    public static final List<Definicion> TODOS = List.of(
            new Definicion(ADMINISTRADOR, "Soporte TI: usuarios, perfiles, parámetros y plan de cuentas", matriz(
                    USUARIOS, EnumSet.of(CONSULTAR, REGISTRAR, EDITAR),
                    PARAMETROS, EnumSet.of(CONSULTAR, REGISTRAR, EDITAR),
                    PLAN_CUENTAS, EnumSet.of(CONSULTAR, REGISTRAR, EDITAR),
                    TIPOS_APORTACION, EnumSet.of(CONSULTAR, REGISTRAR, EDITAR),
                    SOCIOS, EnumSet.of(CONSULTAR),
                    MOVIMIENTOS, EnumSet.of(CONSULTAR),
                    CREDITOS, EnumSet.of(CONSULTAR),
                    CONTABILIDAD, EnumSet.of(CONSULTAR),
                    REPORTES, EnumSet.of(CONSULTAR, EXPORTAR))),
            new Definicion(CAJERO, "Ventanilla: socios, cuentas, depósitos, retiros, solicitudes y cobros", matriz(
                    TIPOS_APORTACION, EnumSet.of(CONSULTAR),
                    SOCIOS, EnumSet.of(CONSULTAR, REGISTRAR, EDITAR),
                    MOVIMIENTOS, EnumSet.of(CONSULTAR, REGISTRAR, EXPORTAR),
                    CREDITOS, EnumSet.of(CONSULTAR, REGISTRAR),
                    REPORTES, EnumSet.of(CONSULTAR))),
            new Definicion(COMITE_CREDITO, "Aprueba o rechaza solicitudes de crédito", matriz(
                    PARAMETROS, EnumSet.of(CONSULTAR),
                    SOCIOS, EnumSet.of(CONSULTAR),
                    MOVIMIENTOS, EnumSet.of(CONSULTAR),
                    CREDITOS, EnumSet.of(CONSULTAR, APROBAR),
                    REPORTES, EnumSet.of(CONSULTAR, EXPORTAR))),
            new Definicion(CONTADOR, "Contador / Auditor: plan de cuentas, Libro Diario, reversos y cierre", matriz(
                    PARAMETROS, EnumSet.of(CONSULTAR),
                    PLAN_CUENTAS, EnumSet.of(CONSULTAR, REGISTRAR, EDITAR),
                    TIPOS_APORTACION, EnumSet.of(CONSULTAR, REGISTRAR, EDITAR),
                    SOCIOS, EnumSet.of(CONSULTAR),
                    MOVIMIENTOS, EnumSet.of(CONSULTAR, EXPORTAR),
                    CREDITOS, EnumSet.of(CONSULTAR),
                    CONTABILIDAD, EnumSet.of(CONSULTAR, REGISTRAR, APROBAR, REVERSAR, EXPORTAR),
                    REPORTES, EnumSet.of(CONSULTAR, EXPORTAR))),
            new Definicion(GERENCIA, "Consulta general y reportes", matriz(
                    PARAMETROS, EnumSet.of(CONSULTAR),
                    PLAN_CUENTAS, EnumSet.of(CONSULTAR),
                    TIPOS_APORTACION, EnumSet.of(CONSULTAR),
                    SOCIOS, EnumSet.of(CONSULTAR),
                    MOVIMIENTOS, EnumSet.of(CONSULTAR),
                    CREDITOS, EnumSet.of(CONSULTAR),
                    CONTABILIDAD, EnumSet.of(CONSULTAR),
                    REPORTES, EnumSet.of(CONSULTAR, EXPORTAR))));

    private PerfilesBase() {
    }

    public static Definicion buscar(String nombre) {
        return TODOS.stream().filter(d -> d.nombre().equals(nombre)).findFirst().orElseThrow();
    }

    /** Permisos planos MODULO:ACCION de un perfil base. */
    public static List<String> permisos(String nombre) {
        return buscar(nombre).permisos().entrySet().stream()
                .flatMap(e -> e.getValue().stream().map(a -> e.getKey().permiso(a)))
                .sorted().toList();
    }

    @SuppressWarnings("unchecked")
    private static Map<Modulo, Set<Accion>> matriz(Object... paresModuloAcciones) {
        Map<Modulo, Set<Accion>> m = new EnumMap<>(Modulo.class);
        for (int i = 0; i < paresModuloAcciones.length; i += 2) {
            m.put((Modulo) paresModuloAcciones[i], (Set<Accion>) paresModuloAcciones[i + 1]);
        }
        return Map.copyOf(m);
    }
}
