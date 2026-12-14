package com.grupo06.cajaahorro.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.grupo06.cajaahorro.dto.AsientoRequest;
import com.grupo06.cajaahorro.dto.AsientoResponse;
import com.grupo06.cajaahorro.dto.CierreDiarioRequest;
import com.grupo06.cajaahorro.dto.CierreDiarioResponse;
import com.grupo06.cajaahorro.exception.ErrorResponse;
import com.grupo06.cajaahorro.service.ServicioContable;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/contabilidad")
@Tag(name = "Contabilidad", description = "Ingresos y egresos administrativos, reversos y cierre diario (RF-019)")
@ApiResponse(responseCode = "400", description = "Datos inválidos",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
@ApiResponse(responseCode = "401", description = "Se requiere una credencial vigente",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
@ApiResponse(responseCode = "403", description = "Falta el permiso para la operación",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
@ApiResponse(responseCode = "409", description = "Jornada cerrada o incumplimiento de una regla contable",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
@RequiredArgsConstructor
public class ContabilidadController {

    private final ServicioContable contabilidad;

    @PostMapping("/asientos")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Registrar un ingreso o egreso administrativo",
            description = "Requiere cuentas activas y partida doble en USD. Escriba cero en el lado sin importe.")
    @ApiResponse(responseCode = "201", description = "Asiento registrado", useReturnTypeSchema = true)
    public AsientoResponse registrar(@Valid @RequestBody AsientoRequest solicitud) {
        return contabilidad.administrativo(solicitud);
    }

    @PostMapping("/asientos/{id}/reverso")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Reversar un asiento administrativo",
            description = "Crea un único contra-asiento en la fecha actual e invierte el Debe y el Haber del original.")
    @ApiResponse(responseCode = "201", description = "Contra-asiento registrado", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Asiento original inexistente",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    public AsientoResponse reversar(@PathVariable Long id) {
        return contabilidad.reversar(id);
    }

    @PostMapping("/cierre-diario")
    @Operation(summary = "Verificar la cuadratura y cerrar el día",
            description = "Una jornada cerrada no admite nuevos asientos. Si hay descuadre responde HTTP 409.")
    @ApiResponse(responseCode = "200", description = "Jornada cerrada y totales comprobados", useReturnTypeSchema = true)
    public CierreDiarioResponse cerrar(@Valid @RequestBody CierreDiarioRequest solicitud) {
        return contabilidad.cerrarDia(solicitud.fecha());
    }
}
