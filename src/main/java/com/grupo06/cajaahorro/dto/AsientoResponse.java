package com.grupo06.cajaahorro.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.grupo06.cajaahorro.model.AsientoContable;
import com.grupo06.cajaahorro.model.TipoAsiento;

public record AsientoResponse(
        Long idAsiento, Long numeroAsiento, Long idAsientoReversado, TipoAsiento tipoAsiento,
        LocalDateTime fechaHora, String glosa, String referencia, List<LineaContable> lineas
) {
    public static AsientoResponse desde(AsientoContable asiento) {
        return new AsientoResponse(asiento.getIdAsiento(), asiento.getNumeroAsiento(),
                asiento.getIdAsientoReversado(), asiento.getTipoAsiento(), asiento.getFechaHora(),
                asiento.getGlosa(), asiento.getReferencia(), asiento.getLineas().stream()
                        .map(l -> new LineaContable(l.getIdCuentaContable(), l.getDebe(), l.getHaber())).toList());
    }
}
