package com.grupo06.cajaahorro.dto.validacion;

import java.lang.annotation.*;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

/** Valida una cédula ecuatoriana: 10 dígitos, provincia, tercer dígito y dígito verificador (RF-005). */
@Documented
@Constraint(validatedBy = CedulaEcuatorianaValidator.class)
@Target({ ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT })
@Retention(RetentionPolicy.RUNTIME)
public @interface CedulaEcuatoriana {
    String message() default "La cédula no es válida: debe tener 10 dígitos y un dígito verificador correcto";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
