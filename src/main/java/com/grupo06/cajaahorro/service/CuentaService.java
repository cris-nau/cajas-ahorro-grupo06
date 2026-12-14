package com.grupo06.cajaahorro.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.grupo06.cajaahorro.dto.AperturaCuentaRequest;
import com.grupo06.cajaahorro.dto.CambioEstadoCuentaRequest;
import com.grupo06.cajaahorro.dto.CuentaResponse;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.Cuenta;
import com.grupo06.cajaahorro.model.EstadoCuenta;
import com.grupo06.cajaahorro.model.EstadoSocio;
import com.grupo06.cajaahorro.model.Socio;
import com.grupo06.cajaahorro.model.TipoCuenta;
import com.grupo06.cajaahorro.repository.CuentaRepository;

/** Reglas de apertura y estado de cuentas (RF-006). */
@Service
public class CuentaService {

    private final CuentaRepository cuentaRepository;
    private final SocioService socioService;

    public CuentaService(CuentaRepository cuentaRepository, SocioService socioService) {
        this.cuentaRepository = cuentaRepository;
        this.socioService = socioService;
    }

    /**
     * Abre la cuenta con saldo USD 0.00. El depósito inicial se registra después como
     * movimiento (RF-008, Módulo 3), para que genere su comprobante y su asiento contable.
     */
    @Transactional
    public CuentaResponse abrir(AperturaCuentaRequest req) {
        Socio socio = socioService.obtener(req.idSocio());
        if (socio.getEstado() != EstadoSocio.ACTIVO) {
            throw new ReglaNegocioException("Solo se pueden abrir cuentas a socios activos", "idSocio");
        }
        Cuenta cuenta = new Cuenta();
        cuenta.setSocio(socio);
        cuenta.setTipoCuenta(req.tipoCuenta());
        cuenta.setNumeroCuenta(generarNumeroUnico(req.tipoCuenta()));
        cuenta.setFechaApertura(LocalDate.now());
        cuenta.setSaldo(BigDecimal.ZERO.setScale(2));
        cuenta.setSaldoPignorado(BigDecimal.ZERO.setScale(2));
        cuenta.setEstado(EstadoCuenta.ACTIVA);
        return CuentaResponse.desde(cuentaRepository.save(cuenta));
    }

    @Transactional(readOnly = true)
    public CuentaResponse buscarPorId(Integer id) {
        return CuentaResponse.desde(obtener(id));
    }

    @Transactional(readOnly = true)
    public CuentaResponse buscarPorNumero(String numero) {
        return cuentaRepository.findByNumeroCuenta(numero)
                .map(CuentaResponse::desde)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe la cuenta " + numero));
    }

    @Transactional(readOnly = true)
    public List<CuentaResponse> listarPorSocio(Integer idSocio) {
        socioService.obtener(idSocio); // 404 si el socio no existe
        return cuentaRepository.findBySocioIdSocioOrderByIdCuentaAsc(idSocio)
                .stream().map(CuentaResponse::desde).toList();
    }

    /** Bloquear o cerrar solo con saldo 0.00 y sin valores en garantía; una cuenta cerrada no se reabre. */
    @Transactional
    public CuentaResponse cambiarEstado(Integer id, CambioEstadoCuentaRequest req) {
        // Serializar el cierre con depósitos y retiros antes de comprobar el saldo.
        Cuenta cuenta = cuentaRepository.findForUpdateByIdCuenta(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe una cuenta con id " + id));
        EstadoCuenta nuevo = req.estado();

        if (cuenta.getEstado() == EstadoCuenta.CERRADA) {
            throw new ReglaNegocioException("La cuenta está cerrada y no puede cambiar de estado", "estado");
        }
        if (nuevo != EstadoCuenta.ACTIVA) {
            if (cuenta.getSaldo().compareTo(BigDecimal.ZERO) != 0) {
                throw new ReglaNegocioException(
                        "Solo se puede bloquear o cerrar una cuenta con saldo USD 0.00", "estado");
            }
            if (cuenta.getSaldoPignorado().compareTo(BigDecimal.ZERO) != 0) {
                throw new ReglaNegocioException(
                        "La cuenta respalda créditos (saldo pignorado) y no puede bloquearse ni cerrarse", "estado");
            }
        }
        cuenta.setEstado(nuevo);
        return CuentaResponse.desde(cuenta);
    }

    /** Usado por los módulos de movimientos y créditos. */
    @Transactional(readOnly = true)
    public Cuenta obtener(Integer id) {
        return cuentaRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe una cuenta con id " + id));
    }

    /** Formato: AHO-2026-123456 o APO-2026-123456; se verifica que no exista (numeración irrepetible). */
    private String generarNumeroUnico(TipoCuenta tipo) {
        String prefijo = (tipo == TipoCuenta.AHORRO_VISTA ? "AHO-" : "APO-") + LocalDate.now().getYear() + "-";
        String numero;
        do {
            numero = prefijo + String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
        } while (cuentaRepository.existsByNumeroCuenta(numero));
        return numero;
    }
}
