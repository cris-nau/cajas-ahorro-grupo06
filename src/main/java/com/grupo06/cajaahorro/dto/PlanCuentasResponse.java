package com.grupo06.cajaahorro.dto;

import java.util.List;

import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.Naturaleza;
import com.grupo06.cajaahorro.model.PlanCuentas;

/** subcuentas solo se llena en la vista de árbol. */
public record PlanCuentasResponse(
        Integer idCuentaContable,
        String codigo,
        String nombre,
        int nivel,
        Naturaleza naturaleza,
        Integer idCuentaPadre,
        String codigoPadre,
        Integer idContrapartida,
        String codigoContrapartida,
        EstadoRegistro estado,
        List<PlanCuentasResponse> subcuentas
) {
    public static PlanCuentasResponse desde(PlanCuentas c) {
        return desde(c, null);
    }

    public static PlanCuentasResponse desde(PlanCuentas c, List<PlanCuentasResponse> subcuentas) {
        return new PlanCuentasResponse(
                c.getIdCuentaContable(), c.getCodigo(), c.getNombre(), c.getNivel(), c.getNaturaleza(),
                c.getPadre() != null ? c.getPadre().getIdCuentaContable() : null,
                c.getPadre() != null ? c.getPadre().getCodigo() : null,
                c.getContrapartida() != null ? c.getContrapartida().getIdCuentaContable() : null,
                c.getContrapartida() != null ? c.getContrapartida().getCodigo() : null,
                c.getEstado(), subcuentas);
    }
}
