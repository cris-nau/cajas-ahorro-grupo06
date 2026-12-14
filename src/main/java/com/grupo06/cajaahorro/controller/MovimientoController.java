package com.grupo06.cajaahorro.controller;

import java.io.IOException;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.grupo06.cajaahorro.dto.MovimientoRequest;
import com.grupo06.cajaahorro.dto.MovimientoResponse;
import com.grupo06.cajaahorro.exception.ErrorResponse;
import com.grupo06.cajaahorro.service.ServicioMovimiento;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import static com.grupo06.cajaahorro.model.TipoCuenta.*;
import static com.grupo06.cajaahorro.model.TipoMovimiento.*;

@RestController
@RequestMapping("/api/movimientos")
@Tag(name = "Movimientos", description = "Ventanilla. Enviar confirmar=false para revisar y true para registrar.")
@ApiResponse(responseCode = "400", description = "Revise los campos de la solicitud",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
@ApiResponse(responseCode = "401", description = "Credencial ausente o inválida",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
@ApiResponse(responseCode = "403", description = "Operación no autorizada",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
@ApiResponse(responseCode = "404", description = "Cuenta o comprobante no disponible",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
@ApiResponse(responseCode = "409", description = "Regla de negocio incumplida o configuración incompleta",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
@RequiredArgsConstructor
public class MovimientoController {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private final ServicioMovimiento servicio;

    @PostMapping("/ahorros/depositos")
    @Operation(summary = "RF-008 · Depositar en ahorros", description = "Número de cuenta, monto en USD y concepto.")
    @ApiResponse(responseCode = "200", description = "Resumen o comprobante confirmado",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = MovimientoResponse.class)))
    public MovimientoResponse depositarAhorro(@Valid @RequestBody MovimientoRequest req) {
        return servicio.procesar(AHORRO_VISTA, DEPOSITO, req);
    }

    @PostMapping("/ahorros/retiros")
    @Operation(summary = "RF-009 · Retirar de ahorros", description = "Indique el respaldo en concepto. Se verifica el tope diario.")
    @ApiResponse(responseCode = "200", description = "Resumen o comprobante confirmado",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = MovimientoResponse.class)))
    public MovimientoResponse retirarAhorro(@Valid @RequestBody MovimientoRequest req) {
        return servicio.procesar(AHORRO_VISTA, RETIRO, req);
    }

    @PostMapping("/aportaciones/depositos")
    @Operation(summary = "RF-010 · Depositar una aportación", description = "Requiere tipo de aportación vigente y período AAAA-MM.")
    @ApiResponse(responseCode = "200", description = "Resumen o comprobante confirmado",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = MovimientoResponse.class)))
    public MovimientoResponse depositarAporte(@Valid @RequestBody MovimientoRequest req) {
        return servicio.procesar(APORTACION, DEPOSITO, req);
    }

    @PostMapping("/aportaciones/retiros")
    @Operation(summary = "RF-011 · Retirar aportaciones", description = "Indique el tipo y el motivo en concepto. Se verifican las garantías.")
    @ApiResponse(responseCode = "200", description = "Resumen o comprobante confirmado",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = MovimientoResponse.class)))
    public MovimientoResponse retirarAporte(@Valid @RequestBody MovimientoRequest req) {
        return servicio.procesar(APORTACION, RETIRO, req);
    }

    public enum FormatoComprobante { PDF, XLSX }

    @GetMapping("/comprobantes/{numero}")
    @Operation(summary = "Descargar un comprobante ya emitido")
    @ApiResponse(responseCode = "200", description = "Comprobante de ventanilla", content = {
            @Content(mediaType = "application/pdf", schema = @Schema(type = "string", format = "binary")),
            @Content(mediaType = XLSX, schema = @Schema(type = "string", format = "binary"))})
    public ResponseEntity<byte[]> comprobante(@PathVariable String numero,
            @RequestParam(defaultValue = "PDF") FormatoComprobante formato) throws IOException {
        var tabla = servicio.comprobante(numero);
        boolean pdf = formato == FormatoComprobante.PDF;
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(pdf ? MediaType.APPLICATION_PDF : MediaType.parseMediaType(XLSX))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=comprobante." + (pdf ? "pdf" : "xlsx"))
                .body(pdf ? tabla.pdf() : tabla.xlsx());
    }
}
