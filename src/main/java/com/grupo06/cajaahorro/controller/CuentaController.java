package com.grupo06.cajaahorro.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.grupo06.cajaahorro.dto.AperturaCuentaRequest;
import com.grupo06.cajaahorro.dto.CambioEstadoCuentaRequest;
import com.grupo06.cajaahorro.dto.CuentaResponse;
import com.grupo06.cajaahorro.service.CuentaService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/cuentas")
@Tag(name = "Cuentas", description = "Módulo 2: apertura y gestión de cuentas de ahorro y aportación (RF-006)")
public class CuentaController {

    private final CuentaService cuentaService;

    public CuentaController(CuentaService cuentaService) {
        this.cuentaService = cuentaService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Abrir una cuenta",
            description = "Solo para socios activos. Asigna número único y saldo inicial USD 0.00.")
    public CuentaResponse abrir(@Valid @RequestBody AperturaCuentaRequest req) {
        return cuentaService.abrir(req);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consultar una cuenta por id")
    public CuentaResponse buscarPorId(@PathVariable Integer id) {
        return cuentaService.buscarPorId(id);
    }

    @GetMapping("/socio/{idSocio}")
    @Operation(summary = "Listar las cuentas de un socio")
    public List<CuentaResponse> listarPorSocio(@PathVariable Integer idSocio) {
        return cuentaService.listarPorSocio(idSocio);
    }

    @GetMapping("/numero/{numero}")
    @Operation(summary = "Buscar una cuenta por número (RNF-USA-02)")
    public CuentaResponse buscarPorNumero(@PathVariable String numero) {
        return cuentaService.buscarPorNumero(numero);
    }

    @PatchMapping("/{id}/estado")
    @Operation(summary = "Bloquear, cerrar o reactivar una cuenta",
            description = "Bloquear o cerrar exige saldo USD 0.00 y sin saldo pignorado. Una cuenta cerrada no se reabre.")
    public CuentaResponse cambiarEstado(@PathVariable Integer id, @Valid @RequestBody CambioEstadoCuentaRequest req) {
        return cuentaService.cambiarEstado(id, req);
    }
}
