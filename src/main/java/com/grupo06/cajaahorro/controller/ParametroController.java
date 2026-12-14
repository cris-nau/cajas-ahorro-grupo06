package com.grupo06.cajaahorro.controller;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.grupo06.cajaahorro.dto.ParametroRequest;
import com.grupo06.cajaahorro.dto.ParametroResponse;
import com.grupo06.cajaahorro.dto.ParametroVigenteResponse;
import com.grupo06.cajaahorro.model.CodigoParametro;
import com.grupo06.cajaahorro.service.ParametroService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/parametros")
@Tag(name = "Parámetros", description = "Módulo 1: parámetros generales versionados por fecha de vigencia (RF-004)")
public class ParametroController {

    private final ParametroService parametroService;

    public ParametroController(ParametroService parametroService) {
        this.parametroService = parametroService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Registrar un nuevo valor",
            description = "Crea una versión nueva que rige desde la fecha indicada (hoy por defecto). "
                    + "Las operaciones anteriores conservan el valor con el que se hicieron.")
    public ParametroResponse registrar(@Valid @RequestBody ParametroRequest req) {
        return parametroService.registrar(req);
    }

    @GetMapping
    @Operation(summary = "Ver todos los parámetros vigentes",
            description = "Por defecto a la fecha de hoy. Incluye el próximo cambio programado, si existe.")
    public List<ParametroVigenteResponse> listarVigentes(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        return parametroService.listarVigentes(fecha);
    }

    @GetMapping("/{codigo}/vigente")
    @Operation(summary = "Valor de un parámetro en una fecha")
    public ParametroVigenteResponse vigente(@PathVariable CodigoParametro codigo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        return parametroService.vigente(codigo, fecha);
    }

    @GetMapping("/{codigo}/historial")
    @Operation(summary = "Historial de versiones de un parámetro")
    public List<ParametroResponse> historial(@PathVariable CodigoParametro codigo) {
        return parametroService.historial(codigo);
    }
}
