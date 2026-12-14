package com.grupo06.cajaahorro.controller;

import java.io.IOException;
import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.grupo06.cajaahorro.dto.*;
import com.grupo06.cajaahorro.exception.ErrorResponse;
import com.grupo06.cajaahorro.model.EstadoCredito;
import com.grupo06.cajaahorro.model.EstadoSolicitud;
import com.grupo06.cajaahorro.service.ServicioCredito;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/creditos")
@Tag(name = "Créditos", description = "Módulo 4: solicitud, Comité, amortización, desembolso y pago (RF-013 a RF-017)")
@ApiResponse(responseCode = "400", description = "Revise los campos de la solicitud",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
@ApiResponse(responseCode = "401", description = "Debe iniciar sesión",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
@ApiResponse(responseCode = "403", description = "Su perfil no tiene permiso para esta operación",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
@ApiResponse(responseCode = "404", description = "Socio, solicitud, crédito o cuenta no encontrados",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
@ApiResponse(responseCode = "409", description = "Regla de negocio incumplida o configuración incompleta",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
public class CreditoController {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final ServicioCredito servicio;
    public CreditoController(ServicioCredito servicio) {
        this.servicio = servicio;
    }

    @PostMapping("/solicitudes")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "RF-013 · Registrar una solicitud de crédito",
            description = "Queda PENDIENTE_EVALUACION en la bandeja del Comité. Valida socio activo, monto y plazo "
                    + "contra MONTO_MAXIMO_CREDITO y PLAZO_MAXIMO_CREDITO vigentes. No toca cartera ni Libro Diario.")
    public SolicitudCreditoResponse registrar(@Valid @RequestBody SolicitudCreditoRequest req) {
        return servicio.registrarSolicitud(req);
    }

    @GetMapping("/solicitudes")
    @Operation(summary = "Bandeja de solicitudes", description = "Filtro opcional por estado.")
    public List<SolicitudCreditoResponse> solicitudes(@RequestParam(required = false) EstadoSolicitud estado) {
        return servicio.listarSolicitudes(estado);
    }

    @GetMapping("/solicitudes/{numero}/evaluacion")
    @Operation(summary = "RF-014 · Información para el Comité",
            description = "Saldos de ahorro y aportación, historial de créditos y tasa activa vigente.")
    public EvaluacionSolicitudResponse evaluacion(@PathVariable String numero) {
        return servicio.evaluar(numero);
    }

    @PostMapping("/solicitudes/{numero}/resolucion")
    @Operation(summary = "RF-014 · Aprobar o rechazar (solo Comité de Crédito)",
            description = "Dictamen obligatorio. Al aprobar se crea el crédito con la tasa vigente y su tabla de "
                    + "amortización (RF-015). La solicitud resuelta queda bloqueada.")
    public SolicitudCreditoResponse resolver(@PathVariable String numero,
                                             @Valid @RequestBody ResolucionSolicitudRequest req) {
        return servicio.resolver(numero, req);
    }

    @GetMapping
    @Operation(summary = "Listar créditos", description = "Filtros opcionales por cédula y estado.")
    public List<CreditoResponse> listar(@RequestParam(required = false) String cedula,
                                        @RequestParam(required = false) EstadoCredito estado) {
        return servicio.listar(cedula, estado);
    }

    @GetMapping("/{numero}")
    @Operation(summary = "Consultar un crédito con su tabla de amortización")
    public CreditoResponse consultar(@PathVariable String numero) {
        return servicio.consultar(numero);
    }

    @GetMapping("/{numero}/tabla-amortizacion")
    @Operation(summary = "RF-015 · Descargar la tabla de amortización en PDF o Excel",
            description = "La versión JSON está en GET /api/creditos/{numero}. Basta CREDITOS:CONSULTAR para imprimirla.")
    @ApiResponse(responseCode = "200", description = "Archivo de la tabla", content = {
            @Content(mediaType = "application/pdf", schema = @Schema(type = "string", format = "binary")),
            @Content(mediaType = XLSX, schema = @Schema(type = "string", format = "binary"))})
    public ResponseEntity<byte[]> tabla(@PathVariable String numero,
                                        @RequestParam(defaultValue = "PDF") FormatoReporte formato) throws IOException {
        if (formato == FormatoReporte.JSON) {
            formato = FormatoReporte.PDF;
        }
        var tabla = servicio.tablaExportable(numero);
        boolean pdf = formato == FormatoReporte.PDF;
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(pdf ? MediaType.APPLICATION_PDF : MediaType.parseMediaType(XLSX))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=amortizacion-" + numero + (pdf ? ".pdf" : ".xlsx"))
                .body(pdf ? tabla.pdf() : tabla.xlsx());
    }

    @PostMapping("/{numero}/desembolso")
    @Operation(summary = "RF-016 · Desembolsar un crédito APROBADO",
            description = "confirmar=false devuelve el resumen para el modal (RNF-USA-03). confirmar=true crea el "
                    + "asiento (Debe cartera, Haber caja o depósitos a la vista), pasa el crédito a VIGENTE y fija "
                    + "los vencimientos desde hoy. Con ACREDITACION también registra el depósito en la cuenta.")
    public DesembolsoResponse desembolsar(@PathVariable String numero, @Valid @RequestBody DesembolsoRequest req) {
        return servicio.desembolsar(numero, req);
    }

    @PostMapping("/{numero}/pagos")
    @Operation(summary = "RF-017 · Cobrar cuotas en orden cronológico",
            description = "Cobra las siguientes N cuotas con mora si están atrasadas (TASA_MORA, año de 360 días). "
                    + "confirmar=false devuelve el valor a cobrar; true crea el asiento (Debe caja; Haber cartera, "
                    + "intereses y mora), emite el recibo y pasa el crédito a CANCELADO al pagar la última cuota.")
    public PagoCuotasResponse pagar(@PathVariable String numero, @Valid @RequestBody PagoCuotasRequest req) {
        return servicio.pagar(numero, req);
    }
}
