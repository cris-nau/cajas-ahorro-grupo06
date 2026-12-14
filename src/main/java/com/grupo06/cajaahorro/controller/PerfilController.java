package com.grupo06.cajaahorro.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.grupo06.cajaahorro.dto.CambioEstadoPerfilRequest;
import com.grupo06.cajaahorro.dto.CatalogoPermisosResponse;
import com.grupo06.cajaahorro.dto.PerfilRequest;
import com.grupo06.cajaahorro.dto.PerfilResponse;
import com.grupo06.cajaahorro.service.PerfilService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/perfiles")
@Tag(name = "Perfiles", description = "Módulo 1: perfiles y matriz de permisos (RF-002)")
public class PerfilController {

    private final PerfilService perfilService;

    public PerfilController(PerfilService perfilService) {
        this.perfilService = perfilService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Crear un perfil con su matriz de permisos")
    public PerfilResponse crear(@Valid @RequestBody PerfilRequest req) {
        return perfilService.crear(req);
    }

    @GetMapping
    @Operation(summary = "Listar perfiles")
    public List<PerfilResponse> listar() {
        return perfilService.listar();
    }

    @GetMapping("/catalogo-permisos")
    @Operation(summary = "Módulos y acciones disponibles para la matriz de permisos")
    public CatalogoPermisosResponse catalogo() {
        return perfilService.catalogo();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consultar un perfil por id")
    public PerfilResponse buscarPorId(@PathVariable Integer id) {
        return perfilService.buscarPorId(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Editar un perfil y sus permisos",
            description = "Los usuarios reciben los permisos nuevos en su próximo inicio de sesión.")
    public PerfilResponse actualizar(@PathVariable Integer id, @Valid @RequestBody PerfilRequest req) {
        return perfilService.actualizar(id, req);
    }

    @PatchMapping("/{id}/estado")
    @Operation(summary = "Activar o inactivar un perfil")
    public PerfilResponse cambiarEstado(@PathVariable Integer id, @Valid @RequestBody CambioEstadoPerfilRequest req) {
        return perfilService.cambiarEstado(id, req);
    }
}
