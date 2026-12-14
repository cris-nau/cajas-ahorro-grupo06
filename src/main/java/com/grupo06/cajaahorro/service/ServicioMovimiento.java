package com.grupo06.cajaahorro.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.grupo06.cajaahorro.dto.LineaContable;
import com.grupo06.cajaahorro.dto.MovimientoRequest;
import com.grupo06.cajaahorro.dto.MovimientoResponse;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.*;
import com.grupo06.cajaahorro.repository.CuentaRepository;
import com.grupo06.cajaahorro.repository.MovimientoRepository;
import com.grupo06.cajaahorro.repository.ReglasMovimientoRepository;

import lombok.RequiredArgsConstructor;

import static com.grupo06.cajaahorro.model.TipoCuenta.*;
import static com.grupo06.cajaahorro.model.TipoMovimiento.*;
import static com.grupo06.cajaahorro.service.AccionFinanciera.*;

@Service
@RequiredArgsConstructor
public class ServicioMovimiento {

    private final CuentaRepository cuentas;
    private final MovimientoRepository movimientos;
    private final ReglasMovimientoRepository reglas;
    private final AccesoFinanciero acceso;
    private final Optional<ConfiguracionMovimiento> configuracion;
    private final Optional<LiquidacionAutorizada> liquidacion;
    private final ServicioContable contable;
    private final AuditoriaFinanciera auditoria;

    @Transactional
    public MovimientoResponse procesar(TipoCuenta tipo, TipoMovimiento operacion, MovimientoRequest req) {
        Integer usuario = acceso.exigir(permiso(tipo, operacion));
        Cuenta cuenta = cuentas.findForUpdateByNumeroCuenta(req.numeroCuenta())
                .orElseThrow(() -> new RecursoNoEncontradoException("Cuenta no disponible"));
        if (cuenta.getEstado() != EstadoCuenta.ACTIVA || cuenta.getTipoCuenta() != tipo) {
            throw new ReglaNegocioException("Use una cuenta activa del tipo solicitado", "numeroCuenta");
        }
        Socio socio = movimientos.bloquearSocio(cuenta.getSocio().getIdSocio());
        LocalDateTime fecha = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
        BigDecimal previo = cuenta.getSaldo();
        BigDecimal nuevo = Movimiento.calcularSaldo(cuenta, operacion, req.monto());
        BigDecimal monto = req.monto().setScale(2);
        if (operacion == RETIRO && (req.concepto() == null || req.concepto().isBlank())) {
            throw new ReglaNegocioException("Indique el respaldo o motivo del retiro", "concepto");
        }

        ConfiguracionMovimiento config = configuracion.orElseThrow(ServicioMovimiento::sinMapeo);
        Integer cuentaAporte = null;
        if (tipo == APORTACION) {
            cuentaAporte = validarAporte(req, operacion, cuenta, socio, usuario, monto);
        } else {
            if (req.idTipoAportacion() != null || req.periodo() != null) {
                throw new ReglaNegocioException("Los ahorros no reciben tipo de aportación ni período", "numeroCuenta");
            }
            if (operacion == RETIRO) {
                validarLimite(config, cuenta.getIdCuenta(), fecha.toLocalDate(), monto);
            }
        }
        var mapeo = config.cuentas(tipo, operacion, cuentaAporte).orElseThrow(ServicioMovimiento::sinMapeo);
        if (mapeo.debe() == null || mapeo.haber() == null || mapeo.debe().equals(mapeo.haber())
                || (cuentaAporte != null && !cuentaAporte.equals(mapeo.debe()) && !cuentaAporte.equals(mapeo.haber()))) {
            throw sinMapeo();
        }

        String titular = socio.getNombres() + " " + socio.getApellidos();
        if (!Boolean.TRUE.equals(req.confirmar())) {
            return new MovimientoResponse(titular, cuenta.getNumeroCuenta(), tipo, operacion, monto, nuevo,
                    req.concepto(), req.idTipoAportacion(), req.periodo(), null, null, null);
        }

        Long id = movimientos.reservarNumero();
        String glosa = operacion + " " + tipo + " · Comprobante " + id;
        var asiento = contable.automatico(usuario, fecha, glosa, id.toString(), List.of(
                new LineaContable(mapeo.debe(), monto, BigDecimal.ZERO),
                new LineaContable(mapeo.haber(), BigDecimal.ZERO, monto)));
        cuenta.setSaldo(nuevo);
        cuentas.flush();
        Movimiento movimiento = new Movimiento(id, cuenta, asiento, operacion, monto, req.idTipoAportacion(),
                req.concepto(), req.periodo());
        movimientos.insertar(movimiento);
        auditoria.registrar(usuario, fecha, tipo == APORTACION ? "APORTACIONES" : "AHORROS",
                operacion.name(), "Movimiento", id, previo.toPlainString(), nuevo.toPlainString());
        return new MovimientoResponse(titular, cuenta.getNumeroCuenta(), tipo, operacion, monto, nuevo,
                req.concepto(), req.idTipoAportacion(), req.periodo(), fecha, id.toString(), asiento.getNumeroAsiento());
    }

    private static AccionFinanciera permiso(TipoCuenta tipo, TipoMovimiento operacion) {
        if (tipo == AHORRO_VISTA) {
            return operacion == DEPOSITO ? DEPOSITAR_AHORRO : RETIRAR_AHORRO;
        }
        return operacion == DEPOSITO ? DEPOSITAR_APORTACION : RETIRAR_APORTACION;
    }

    private static ReglaNegocioException sinMapeo() {
        return new ReglaNegocioException("Falta el mapeo contable válido de la operación");
    }

    private void validarLimite(ConfiguracionMovimiento config, Integer cuenta, LocalDate dia, BigDecimal monto) {
        String codigo = config.codigoLimiteDiario();
        BigDecimal limite = Optional.ofNullable(codigo).filter(c -> !c.isBlank())
                .flatMap(c -> reglas.limite(c, dia)).filter(v -> v.signum() >= 0)
                .orElseThrow(() -> new ReglaNegocioException("No hay un límite diario de retiro vigente"));
        if (movimientos.retiradoEnElDia(cuenta, dia).add(monto).compareTo(limite) > 0) {
            throw new ReglaNegocioException("El retiro supera el límite diario acumulado", "monto");
        }
    }

    private Integer validarAporte(MovimientoRequest req, TipoMovimiento operacion, Cuenta cuenta, Socio socio,
                                  Integer usuario, BigDecimal monto) {
        Integer id = cuenta.getIdCuenta();
        Integer tipo = req.idTipoAportacion();
        var regla = Optional.ofNullable(tipo).flatMap(reglas::tipo)
                .orElseThrow(() -> new ReglaNegocioException("Indique un tipo de aportación válido", "idTipoAportacion"));
        if (operacion == DEPOSITO) {
            if (socio.getEstado() != EstadoSocio.ACTIVO || !regla.activo()) {
                throw new ReglaNegocioException("El socio y el tipo de aportación deben estar activos");
            }
            if (req.periodo() == null) {
                throw new ReglaNegocioException("Indique el período de la aportación", "periodo");
            }
            int diferencia = monto.compareTo(regla.minimo());
            if (diferencia < 0 || (regla.fijo() && diferencia != 0)) {
                throw new ReglaNegocioException("El monto incumple el mínimo o valor fijo del tipo", "monto");
            }
        } else {
            if (cuenta.getSaldoPignorado().signum() > 0 || reglas.garantizaCredito(id)) {
                throw new ReglaNegocioException("Las aportaciones garantizan un crédito", "numeroCuenta");
            }
            // Una cuenta admite varios tipos. El saldo de un tipo restringido no financia retiros de otro.
            if (movimientos.saldoDelTipo(id, tipo).compareTo(monto) < 0) {
                throw new ReglaNegocioException("Saldo insuficiente en el tipo de aportación", "monto");
            }
            if (!regla.permiteRetiro() && !liquidacion.map(l -> l.verificar(usuario, id, tipo, monto)).orElse(false)) {
                throw new ReglaNegocioException("El tipo exige una liquidación autorizada", "idTipoAportacion");
            }
        }
        return regla.cuentaContable();
    }

    @Transactional(readOnly = true)
    public TablaExportable comprobante(String numero) {
        acceso.exigir(EXPORTAR_COMPROBANTE);
        Movimiento m = movimientos.buscarComprobante(numero)
                .orElseThrow(() -> new RecursoNoEncontradoException("Comprobante no disponible"));
        return new TablaExportable("Comprobante", "N.º " + m.getNumeroComprobante(),
                List.of("Concepto", "Valor"), new int[]{30, 70}, List.of(
                List.of("Fecha y hora", m.getFechaHora().toString()),
                List.of("Cuenta", m.getCuenta().getNumeroCuenta()),
                List.of("Operación", m.getTipoMovimiento().name()),
                List.of("Monto USD", m.getMonto()),
                List.of("Saldo posterior USD", m.getSaldoPosterior()),
                List.of("Concepto", m.getConcepto() == null ? "" : m.getConcepto()),
                List.of("Período", m.getPeriodo() == null ? "" : m.getPeriodo()),
                List.of("Asiento", m.getAsiento().getNumeroAsiento().toString())));
    }
}
