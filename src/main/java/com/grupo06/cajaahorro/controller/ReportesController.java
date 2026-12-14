package com.grupo06.cajaahorro.controller;

import java.io.IOException;
import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.grupo06.cajaahorro.dto.CarteraCreditosResponse;
import com.grupo06.cajaahorro.dto.FormatoReporte;
import com.grupo06.cajaahorro.dto.HistorialAhorrosResponse;
import com.grupo06.cajaahorro.dto.ResumenAportacionesResponse;
import com.grupo06.cajaahorro.exception.ErrorResponse;
import com.grupo06.cajaahorro.model.EstadoCredito;
import com.grupo06.cajaahorro.service.ServicioReportes;
import com.grupo06.cajaahorro.service.TablaExportable;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/reportes")
@Tag(name = "Reportes", description = "Módulo 6: Historial de Ahorros, Resumen de Aportaciones y Cartera (RF-021, RF-022)")
@ApiResponse(responseCode = "401", description = "Debe iniciar sesión",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
@ApiResponse(responseCode = "403", description = "Sin permiso para consultar o exportar reportes",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
@ApiResponse(responseCode = "404", description = "No hay cuentas con esos datos",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
@ApiResponse(responseCode = "409", description = "Fechas o filtros incoherentes",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
public class ReportesController {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final ServicioReportes servicio;

    public ReportesController(ServicioReportes servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/historial-ahorros")
    @Operation(summary = "RF-021 (a) · Historial de Ahorros",
            description = "Por número de cuenta o cédula. Saldo inicial + ingresos − egresos = saldo al corte.")
    public ResponseEntity<?> historial(@RequestParam(required = false) String numeroCuenta,
                                       @RequestParam(required = false) String cedula,
                                       @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                       @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                       @RequestParam(defaultValue = "JSON") FormatoReporte formato) throws IOException {
        servicio.exigirFormato(formato);
        HistorialAhorrosResponse r = servicio.historialAhorros(numeroCuenta, cedula, desde, hasta);
        return responder(formato, r, () -> ServicioReportes.tabla(r), "historial-ahorros");
    }

    @GetMapping("/resumen-aportaciones")
    @Operation(summary = "RF-021 (b) · Resumen de Aportaciones",
            description = "Por cuenta o cédula y tipo opcional. Saldo inicial + aportado − retirado = saldo neto.")
    public ResponseEntity<?> aportaciones(@RequestParam(required = false) String numeroCuenta,
                                          @RequestParam(required = false) String cedula,
                                          @RequestParam(required = false) Integer idTipoAportacion,
                                          @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                          @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                          @RequestParam(defaultValue = "JSON") FormatoReporte formato)
            throws IOException {
        servicio.exigirFormato(formato);
        ResumenAportacionesResponse r = servicio.resumenAportaciones(numeroCuenta, cedula, idTipoAportacion,
                desde, hasta);
        return responder(formato, r, () -> ServicioReportes.tabla(r), "resumen-aportaciones");
    }

    @GetMapping("/cartera-creditos")
    @Operation(summary = "RF-022 · Cartera de Créditos",
            description = "Créditos desembolsados en el rango, a la fecha de corte. Capital pendiente + intereses "
                    + "pendientes = total de cuotas pendientes. Estado opcional: VIGENTE, VENCIDO o CANCELADO.")
    public ResponseEntity<?> cartera(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                     @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                                     @RequestParam(required = false) EstadoCredito estado,
                                     @RequestParam(required = false) String cedula,
                                     @RequestParam(defaultValue = "JSON") FormatoReporte formato) throws IOException {
        servicio.exigirFormato(formato);
        CarteraCreditosResponse r = servicio.carteraCreditos(desde, hasta, estado, cedula);
        return responder(formato, r, () -> ServicioReportes.tabla(r), "cartera-creditos");
    }

    @FunctionalInterface
    private interface Tabla {
        TablaExportable crear();
    }

    private static ResponseEntity<?> responder(FormatoReporte formato, Object json, Tabla tabla, String nombre)
            throws IOException {
        var respuesta = ResponseEntity.ok().cacheControl(CacheControl.noStore());
        if (formato == FormatoReporte.JSON) {
            return respuesta.contentType(MediaType.APPLICATION_JSON).body(json);
        }
        boolean pdf = formato == FormatoReporte.PDF;
        var t = tabla.crear();
        return respuesta.contentType(pdf ? MediaType.APPLICATION_PDF : MediaType.parseMediaType(XLSX))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + nombre + (pdf ? ".pdf" : ".xlsx"))
                .body(pdf ? t.pdf() : t.xlsx());
    }
}
