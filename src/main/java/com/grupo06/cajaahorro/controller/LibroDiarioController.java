package com.grupo06.cajaahorro.controller;

import java.io.IOException;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.grupo06.cajaahorro.dto.FiltroLibroDiario;
import com.grupo06.cajaahorro.dto.FiltroLibroDiario.Formato;
import com.grupo06.cajaahorro.dto.LibroDiarioResponse;
import com.grupo06.cajaahorro.exception.ErrorResponse;
import com.grupo06.cajaahorro.service.LibroDiarioService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/reportes/libro-diario")
@Tag(name = "Libro Diario", description = "Módulo 6: consulta y exportación contable (RF-020)")
public class LibroDiarioController {
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final LibroDiarioService servicio;

    public LibroDiarioController(LibroDiarioService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    @Operation(summary = "Consultar el Libro Diario o descargarlo en PDF o Excel",
            description = "Requiere permiso de consulta. Los totales corresponden a las líneas filtradas.")
    @ApiResponse(responseCode = "200", description = "Detalle cronológico y totales en USD", content = {
            @Content(mediaType = "application/json", schema = @Schema(implementation = LibroDiarioResponse.class)),
            @Content(mediaType = "application/pdf", schema = @Schema(type = "string", format = "binary")),
            @Content(mediaType = XLSX, schema = @Schema(type = "string", format = "binary"))})
    @ApiResponse(responseCode = "400", description = "Filtros inválidos",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "401", description = "Se requiere autenticación",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "403", description = "Sin permiso para consultar o exportar",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "409", description = "Rango de fechas invertido",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<?> consultar(@Valid @ModelAttribute @ParameterObject FiltroLibroDiario filtro)
            throws IOException {
        var diario = servicio.consultar(filtro);
        var respuesta = ResponseEntity.ok().cacheControl(CacheControl.noStore());
        if (filtro.formato() == Formato.JSON) {
            return respuesta.contentType(MediaType.APPLICATION_JSON).body(diario);
        }
        var tabla = LibroDiarioService.tabla(diario);
        boolean pdf = filtro.formato() == Formato.PDF;
        return respuesta.contentType(pdf ? MediaType.APPLICATION_PDF : MediaType.parseMediaType(XLSX))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=libro-diario." + (pdf ? "pdf" : "xlsx"))
                .body(pdf ? tabla.pdf() : tabla.xlsx());
    }
}
