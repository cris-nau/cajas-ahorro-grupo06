package com.grupo06.cajaahorro.dto;

import com.grupo06.cajaahorro.model.Naturaleza;

import jakarta.validation.constraints.*;

/**
 * Cuenta contable (RF-003). Códigos numéricos del CUC-SEPS: el grupo es un dígito (1 a 5) y cada
 * subcuenta empieza con el código de su padre, por ejemplo 1 > 11 > 1101 > 110105.
 * La naturaleza solo es obligatoria en las cuentas de grupo: las subcuentas heredan la del padre.
 */
public record PlanCuentasRequest(
        @NotBlank(message = "El código es obligatorio")
        @Pattern(regexp = "^\\d{1,20}$", message = "El código debe tener solo dígitos (máximo 20)")
        String codigo,

        @NotBlank(message = "El nombre es obligatorio")
        @Size(max = 100, message = "El nombre no puede superar 100 caracteres")
        String nombre,

        Naturaleza naturaleza,

        /** Vacío para una cuenta de grupo (nivel 1). */
        Integer idCuentaPadre,

        /** Cuenta del otro lado del asiento automático, por ejemplo Caja. */
        Integer idContrapartida
) {}
