package com.grupo06.cajaahorro.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.grupo06.cajaahorro.dto.CambioClaveRequest;
import com.grupo06.cajaahorro.dto.LoginRequest;
import com.grupo06.cajaahorro.dto.LoginResponse;
import com.grupo06.cajaahorro.dto.SesionResponse;
import com.grupo06.cajaahorro.service.AutenticacionService;
import com.grupo06.cajaahorro.service.UsuarioActual;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Autenticación", description = "Inicio de sesión con JWT (RNF-SEG-01)")
public class AutenticacionController {

    private final AutenticacionService autenticacionService;
    private final UsuarioActual usuarioActual;

    public AutenticacionController(AutenticacionService autenticacionService, UsuarioActual usuarioActual) {
        this.autenticacionService = autenticacionService;
        this.usuarioActual = usuarioActual;
    }

    @PostMapping("/login")
    @SecurityRequirements // público: no pide token
    @Operation(summary = "Iniciar sesión",
            description = "Devuelve un token válido por 10 minutos. Tras 5 claves incorrectas seguidas "
                    + "el usuario queda bloqueado 15 minutos (HTTP 423).")
    public LoginResponse login(@Valid @RequestBody LoginRequest req) {
        return autenticacionService.login(req);
    }

    @PostMapping("/renovar")
    @Operation(summary = "Renovar el token",
            description = "Devuelve un token nuevo de 10 minutos. Si pasan 10 minutos sin renovarlo, "
                    + "la sesión expira por inactividad (RNF-SEG-06).")
    public LoginResponse renovar() {
        return autenticacionService.renovar();
    }

    @GetMapping("/yo")
    @Operation(summary = "Ver el usuario de la sesión, su perfil y sus permisos")
    public SesionResponse yo() {
        return new SesionResponse(usuarioActual.id(), usuarioActual.nombreUsuario(),
                usuarioActual.perfil(), usuarioActual.permisos());
    }

    @PostMapping("/cambiar-clave")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Cambiar mi clave", description = "Para reemplazar la clave temporal asignada por el administrador.")
    public void cambiarClave(@Valid @RequestBody CambioClaveRequest req) {
        autenticacionService.cambiarClave(req);
    }
}
