package com.grupo06.cajaahorro.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.grupo06.cajaahorro.dto.CredencialSocioResponse;
import com.grupo06.cajaahorro.service.CredencialSocioService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@Tag(name = "Consulta de saldo", description = "Canal web del socio (RF-012, RNF-SEG-05)")
public class CredencialSocioController {

    private final CredencialSocioService servicio;

    public CredencialSocioController(CredencialSocioService servicio) {
        this.servicio = servicio;
    }

    @PostMapping("/api/socios/{id}/credencial-consulta")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Emitir la credencial de consulta del socio",
            description = "La emite ventanilla (SOCIOS:REGISTRAR) para un socio activo. El token dura "
                    + "app.jwt.socio-dias (30 días) y solo permite POST /api/consulta/saldo con la cédula y "
                    + "las cuentas de ese socio. Deja de valer si el socio se inactiva.")
    public CredencialSocioResponse emitir(@PathVariable Integer id) {
        return servicio.emitir(id);
    }
}
