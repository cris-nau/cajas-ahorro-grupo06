package com.grupo06.cajaahorro.dto;

import com.grupo06.cajaahorro.dto.validacion.ConfirmacionExplicita;
import com.grupo06.cajaahorro.model.ModalidadEntrega;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.annotation.JsonDeserialize;

/** RF-016: modalidad de entrega y confirmación modal (RNF-USA-03). */
public record DesembolsoRequest(
        @NotNull(message = "Indique la modalidad: EFECTIVO o ACREDITACION")
        ModalidadEntrega modalidad,

        @Schema(description = "Cuenta de ahorro a la vista del socio. Obligatoria con ACREDITACION.")
        @Size(max = 20, message = "El número de cuenta admite hasta 20 caracteres")
        String numeroCuentaAhorro,

        @Schema(description = "false devuelve el resumen sin guardar. true registra el desembolso.")
        @NotNull(message = "Indique si confirma la operación")
        @JsonDeserialize(using = ConfirmacionExplicita.class)
        Boolean confirmar
) {}
