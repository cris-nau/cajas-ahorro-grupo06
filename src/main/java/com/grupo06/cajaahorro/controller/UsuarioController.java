package com.grupo06.cajaahorro.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.grupo06.cajaahorro.dto.CambioEstadoUsuarioRequest;
import com.grupo06.cajaahorro.dto.RestablecerClaveRequest;
import com.grupo06.cajaahorro.dto.UsuarioCrearRequest;
import com.grupo06.cajaahorro.dto.UsuarioEditarRequest;
import com.grupo06.cajaahorro.dto.UsuarioResponse;
import com.grupo06.cajaahorro.service.UsuarioService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/usuarios")
@Tag(name = "Usuarios", description = "Módulo 1: gestión de usuarios internos (RF-001)")
public class UsuarioController {

    private final UsuarioService usuarioService;

    public UsuarioController(UsuarioService usuarioService) {
        this.usuarioService = usuarioService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Crear un usuario",
            description = "Valida usuario, correo y cédula únicos y la política de clave (RNF-SEG-01).")
    public UsuarioResponse crear(@Valid @RequestBody UsuarioCrearRequest req) {
        return usuarioService.crear(req);
    }

    @GetMapping
    @Operation(summary = "Listar usuarios")
    public List<UsuarioResponse> listar() {
        return usuarioService.listar();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consultar un usuario por id")
    public UsuarioResponse buscarPorId(@PathVariable Integer id) {
        return usuarioService.buscarPorId(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Editar los datos y el perfil de un usuario")
    public UsuarioResponse actualizar(@PathVariable Integer id, @Valid @RequestBody UsuarioEditarRequest req) {
        return usuarioService.actualizar(id, req);
    }

    @PatchMapping("/{id}/estado")
    @Operation(summary = "Activar, desactivar o bloquear un usuario", description = "Los usuarios no se eliminan.")
    public UsuarioResponse cambiarEstado(@PathVariable Integer id, @Valid @RequestBody CambioEstadoUsuarioRequest req) {
        return usuarioService.cambiarEstado(id, req);
    }

    @PatchMapping("/{id}/desbloqueo")
    @Operation(summary = "Quitar el bloqueo por intentos fallidos")
    public UsuarioResponse desbloquear(@PathVariable Integer id) {
        return usuarioService.desbloquear(id);
    }

    @PatchMapping("/{id}/clave")
    @Operation(summary = "Asignar una clave temporal")
    public UsuarioResponse restablecerClave(@PathVariable Integer id, @Valid @RequestBody RestablecerClaveRequest req) {
        return usuarioService.restablecerClave(id, req);
    }
}
