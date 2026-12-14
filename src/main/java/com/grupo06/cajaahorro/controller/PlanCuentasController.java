package com.grupo06.cajaahorro.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.grupo06.cajaahorro.dto.CambioEstadoRegistroRequest;
import com.grupo06.cajaahorro.dto.PlanCuentasRequest;
import com.grupo06.cajaahorro.dto.PlanCuentasResponse;
import com.grupo06.cajaahorro.model.Naturaleza;
import com.grupo06.cajaahorro.service.PlanCuentasService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/plan-cuentas")
@Tag(name = "Plan de cuentas", description = "Módulo 1: plan de cuentas jerárquico CUC-SEPS (RF-003)")
public class PlanCuentasController {

    private final PlanCuentasService planCuentasService;

    public PlanCuentasController(PlanCuentasService planCuentasService) {
        this.planCuentasService = planCuentasService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Crear una cuenta contable",
            description = "El grupo es un dígito (1 Activo, 2 Pasivo, 3 Patrimonio, 4 Gastos, 5 Ingresos). "
                    + "Una subcuenta empieza con el código de su padre y hereda su naturaleza.")
    public PlanCuentasResponse crear(@Valid @RequestBody PlanCuentasRequest req) {
        return planCuentasService.crear(req);
    }

    @GetMapping
    @Operation(summary = "Listar cuentas ordenadas por código",
            description = "Filtros opcionales por naturaleza y solo activas.")
    public List<PlanCuentasResponse> listar(@RequestParam(required = false) Naturaleza naturaleza,
                                            @RequestParam(defaultValue = "false") boolean soloActivas) {
        return planCuentasService.listar(naturaleza, soloActivas);
    }

    @GetMapping("/arbol")
    @Operation(summary = "Ver el plan de cuentas como árbol")
    public List<PlanCuentasResponse> arbol() {
        return planCuentasService.arbol();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consultar una cuenta por id")
    public PlanCuentasResponse buscarPorId(@PathVariable Integer id) {
        return planCuentasService.buscarPorId(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Editar una cuenta",
            description = "Si la cuenta tiene asientos o subcuentas solo se pueden cambiar el nombre y la contrapartida.")
    public PlanCuentasResponse actualizar(@PathVariable Integer id, @Valid @RequestBody PlanCuentasRequest req) {
        return planCuentasService.actualizar(id, req);
    }

    @PatchMapping("/{id}/estado")
    @Operation(summary = "Activar o inactivar una cuenta")
    public PlanCuentasResponse cambiarEstado(@PathVariable Integer id,
                                             @Valid @RequestBody CambioEstadoRegistroRequest req) {
        return planCuentasService.cambiarEstado(id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Eliminar una cuenta sin uso",
            description = "Se rechaza si tiene asientos, subcuentas, es contrapartida o la usa un tipo de aportación.")
    public void eliminar(@PathVariable Integer id) {
        planCuentasService.eliminar(id);
    }
}
