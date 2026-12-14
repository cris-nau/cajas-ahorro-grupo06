package com.grupo06.cajaahorro.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.grupo06.cajaahorro.dto.CambioEstadoSocioRequest;
import com.grupo06.cajaahorro.dto.SocioRequest;
import com.grupo06.cajaahorro.dto.SocioResponse;
import com.grupo06.cajaahorro.service.SocioService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/socios")
@Tag(name = "Socios", description = "Módulo 2: registro y gestión de socios (RF-005)")
public class SocioController {

    private final SocioService socioService;

    public SocioController(SocioService socioService) {
        this.socioService = socioService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Registrar un socio",
            description = "Valida cédula ecuatoriana, que no esté duplicada y la mayoría de edad.")
    public SocioResponse crear(@Valid @RequestBody SocioRequest req) {
        return socioService.crear(req);
    }

    @GetMapping
    @Operation(summary = "Listar socios", description = "Filtro opcional por apellidos (RNF-USA-02).")
    public List<SocioResponse> listar(@RequestParam(required = false) String apellidos) {
        return socioService.listar(apellidos);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consultar un socio por id")
    public SocioResponse buscarPorId(@PathVariable Integer id) {
        return socioService.buscarPorId(id);
    }

    @GetMapping("/cedula/{cedula}")
    @Operation(summary = "Buscar un socio por cédula (RNF-USA-02)")
    public SocioResponse buscarPorCedula(@PathVariable String cedula) {
        return socioService.buscarPorCedula(cedula);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Editar los datos de un socio")
    public SocioResponse actualizar(@PathVariable Integer id, @Valid @RequestBody SocioRequest req) {
        return socioService.actualizar(id, req);
    }

    @PatchMapping("/{id}/estado")
    @Operation(summary = "Activar o inactivar un socio", description = "Los socios no se eliminan.")
    public SocioResponse cambiarEstado(@PathVariable Integer id, @Valid @RequestBody CambioEstadoSocioRequest req) {
        return socioService.cambiarEstado(id, req);
    }
}
