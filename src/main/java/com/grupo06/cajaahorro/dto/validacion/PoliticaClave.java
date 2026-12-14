package com.grupo06.cajaahorro.dto.validacion;

/**
 * Política de contraseña de RNF-SEG-01: al menos 8 caracteres, con letras y números.
 * El máximo de 64 evita el límite de 72 bytes de BCrypt.
 */
public final class PoliticaClave {

    public static final String PATRON = "^(?=.*[A-Za-z])(?=.*\\d)\\S{8,64}$";
    public static final String MENSAJE =
            "La clave debe tener entre 8 y 64 caracteres, sin espacios, e incluir letras y números";

    private PoliticaClave() {
    }
}
