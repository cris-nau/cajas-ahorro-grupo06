package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;

import com.grupo06.cajaahorro.model.CategoriaAportacion;
import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.Periodicidad;
import com.grupo06.cajaahorro.model.TipoAportacion;

public record TipoAportacionResponse(
        Integer idTipoAportacion,
        String nombre,
        CategoriaAportacion categoria,
        Periodicidad periodicidad,
        BigDecimal montoMinimo,
        boolean esMontoFijo,
        boolean permiteRetiro,
        Integer idCuentaContable,
        String codigoCuentaContable,
        String nombreCuentaContable,
        EstadoRegistro estado
) {
    public static TipoAportacionResponse desde(TipoAportacion t) {
        return new TipoAportacionResponse(t.getIdTipoAportacion(), t.getNombre(), t.getCategoria(),
                t.getPeriodicidad(), t.getMontoMinimo(), t.isEsMontoFijo(), t.isPermiteRetiro(),
                t.getCuentaContable().getIdCuentaContable(), t.getCuentaContable().getCodigo(),
                t.getCuentaContable().getNombre(), t.getEstado());
    }
}
