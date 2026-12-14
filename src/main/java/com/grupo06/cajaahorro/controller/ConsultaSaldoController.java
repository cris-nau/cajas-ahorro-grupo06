package com.grupo06.cajaahorro.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.grupo06.cajaahorro.dto.ConsultaSaldoRequest;
import com.grupo06.cajaahorro.dto.ConsultaSaldoResponse;
import com.grupo06.cajaahorro.exception.ErrorResponse;
import com.grupo06.cajaahorro.service.ServicioWebConsulta;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@Tag(name = "Consulta de saldo", description = "Servicio de solo lectura para el titular (RF-012)")
public class ConsultaSaldoController {

    public static final String RUTA = "/api/consulta/saldo";

    private final ServicioWebConsulta servicio;

    public ConsultaSaldoController(ServicioWebConsulta servicio) {
        this.servicio = servicio;
    }

    @PostMapping(RUTA)
    @Operation(summary = "Consultar el saldo y hasta tres movimientos recientes",
            description = "Requiere credencial vigente y acceso a la cuenta del titular. "
                    + "Enviar los identificadores en el cuerpo por HTTPS. Máximo 10 peticiones por IP en 60 segundos.")
    @ApiResponse(responseCode = "200", description = "Saldo en USD y movimientos del más reciente al más antiguo",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ConsultaSaldoResponse.class)))
    @ApiResponse(responseCode = "400", description = "Solicitud inválida",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "401", description = "Falta una credencial válida",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "403", description = "Acceso denegado",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404", description = "Cuenta no disponible",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "429", description = "Se alcanzó el límite de consultas",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    public ConsultaSaldoResponse consultar(@Valid @RequestBody ConsultaSaldoRequest req) {
        return servicio.consultar(req);
    }
}
