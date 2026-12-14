package com.grupo06.cajaahorro.dto;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public record AsientoRequest(
        @NotNull(message = "Indique la fecha del asiento")
        LocalDate fecha,

        @NotBlank(message = "Indique la glosa del asiento")
        @Size(max = 200, message = "La glosa admite hasta 200 caracteres")
        String glosa,

        @Size(max = 50, message = "La referencia admite hasta 50 caracteres")
        String referencia,

        @NotNull(message = "Indique las líneas contables")
        @Size(min = 2, max = 32767, message = "Indique entre 2 y 32767 líneas contables")
        List<@NotNull(message = "La línea no puede ser nula") @Valid LineaContable> lineas
) {}
