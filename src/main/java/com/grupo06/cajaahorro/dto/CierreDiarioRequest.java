package com.grupo06.cajaahorro.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;

public record CierreDiarioRequest(
        @NotNull(message = "Indique la fecha de cierre")
        @PastOrPresent(message = "No se puede cerrar una fecha futura")
        LocalDate fecha
) {}
