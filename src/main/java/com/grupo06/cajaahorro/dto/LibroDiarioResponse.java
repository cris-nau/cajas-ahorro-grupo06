package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record LibroDiarioResponse(
        LocalDate desde, LocalDate hasta, List<Linea> lineas, BigDecimal totalDebe, BigDecimal totalHaber
) {
    public record Linea(
            Long numeroAsiento, LocalDateTime fechaHora, String tipo, String glosa,
            String codigo, String nombre, BigDecimal debe, BigDecimal haber
    ) {}
}
