package com.grupo06.cajaahorro.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.grupo06.cajaahorro.dto.CambioEstadoRegistroRequest;
import com.grupo06.cajaahorro.dto.TipoAportacionRequest;
import com.grupo06.cajaahorro.dto.TipoAportacionResponse;
import com.grupo06.cajaahorro.service.TipoAportacionService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/tipos-aportacion")
@Tag(name = "Tipos de aportación", description = "Catálogo de tipos de aportación (RF-007)")
public class TipoAportacionController {

    private final TipoAportacionService tipoAportacionService;

    public TipoAportacionController(TipoAportacionService tipoAportacionService) {
        this.tipoAportacionService = tipoAportacionService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Crear un tipo de aportación",
            description = "La cuenta contable debe ser de último nivel, de Patrimonio o Ingresos y tener contrapartida.")
    public TipoAportacionResponse crear(@Valid @RequestBody TipoAportacionRequest req) {
        return tipoAportacionService.crear(req);
    }

    @GetMapping
    @Operation(summary = "Listar tipos de aportación", description = "soloActivos=true devuelve los que se ofrecen en ventanilla.")
    public List<TipoAportacionResponse> listar(@RequestParam(defaultValue = "false") boolean soloActivos) {
        return tipoAportacionService.listar(soloActivos);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consultar un tipo por id")
    public TipoAportacionResponse buscarPorId(@PathVariable Integer id) {
        return tipoAportacionService.buscarPorId(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Editar un tipo", description = "Los cambios aplican solo a las aportaciones nuevas.")
    public TipoAportacionResponse actualizar(@PathVariable Integer id, @Valid @RequestBody TipoAportacionRequest req) {
        return tipoAportacionService.actualizar(id, req);
    }

    @PatchMapping("/{id}/estado")
    @Operation(summary = "Activar o inactivar un tipo",
            description = "Un tipo inactivo desaparece de ventanilla pero conserva su historial.")
    public TipoAportacionResponse cambiarEstado(@PathVariable Integer id,
                                                @Valid @RequestBody CambioEstadoRegistroRequest req) {
        return tipoAportacionService.cambiarEstado(id, req);
    }
}
