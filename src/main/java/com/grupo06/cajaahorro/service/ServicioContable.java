package com.grupo06.cajaahorro.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.grupo06.cajaahorro.dto.AsientoRequest;
import com.grupo06.cajaahorro.dto.AsientoResponse;
import com.grupo06.cajaahorro.dto.CierreDiarioResponse;
import com.grupo06.cajaahorro.dto.LineaContable;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.AsientoContable;
import com.grupo06.cajaahorro.model.DetalleAsiento;
import com.grupo06.cajaahorro.model.TipoAsiento;
import com.grupo06.cajaahorro.repository.AsientoRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ServicioContable {

    private final AsientoRepository asientos;
    private final AccesoFinanciero acceso;
    private final AuditoriaFinanciera auditoria;

    /** RF-018. El caso de uso autoriza al operador y abre la transacción del movimiento o crédito. */
    @Transactional(propagation = Propagation.MANDATORY)
    public AsientoContable automatico(Integer idUsuario, LocalDateTime fechaHora, String glosa,
                                      String referencia, List<LineaContable> lineas) {
        return registrar(idUsuario, fechaHora, glosa, referencia, TipoAsiento.AUTOMATICO, lineas);
    }

    @Transactional
    public AsientoResponse administrativo(AsientoRequest solicitud) {
        Integer usuario = acceso.exigir(AccionFinanciera.REGISTRAR_ASIENTO);
        AsientoContable asiento = registrar(usuario, solicitud.fecha().atTime(LocalTime.now()),
                solicitud.glosa(), solicitud.referencia(), TipoAsiento.ADMINISTRATIVO, solicitud.lineas());
        return AsientoResponse.desde(asiento);
    }

    @Transactional
    public AsientoResponse reversar(Long id) {
        Integer usuario = acceso.exigir(AccionFinanciera.REVERSAR_ASIENTO);
        AsientoContable original = asientos.buscarParaReverso(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("El asiento original no existe"));
        if (asientos.tieneReverso(id)) {
            throw new ReglaNegocioException("El asiento ya tiene un reverso", "id");
        }
        AsientoContable reverso = original.generarReverso(asientos.siguienteNumero(), usuario, LocalDateTime.now());
        guardar(reverso);
        return AsientoResponse.desde(reverso);
    }

    @Transactional
    public CierreDiarioResponse cerrarDia(LocalDate fecha) {
        Integer usuario = acceso.exigir(AccionFinanciera.CERRAR_DIA);
        if (fecha.isAfter(LocalDate.now())) {
            throw new ReglaNegocioException("No se puede cerrar una fecha futura", "fecha");
        }
        exigirDiaAbierto(fecha, true);
        var totales = asientos.totales(fecha);
        if (!totales.asientosValidos() || totales.debe().compareTo(totales.haber()) != 0) {
            throw new ReglaNegocioException("Cierre bloqueado por descuadre. Revise el Libro Diario", "fecha");
        }
        auditoria.registrar(usuario, LocalDateTime.now(), "CONTABILIDAD", "CIERRE_DIARIO", "AsientoContable",
                fecha.toEpochDay(), null, "Fecha=" + fecha + ", Debe=" + totales.debe() + ", Haber=" + totales.haber());
        return new CierreDiarioResponse(fecha, totales.debe(), totales.haber());
    }

    private AsientoContable registrar(Integer usuario, LocalDateTime fecha, String glosa, String referencia,
                                       TipoAsiento tipo, List<LineaContable> lineas) {
        if (lineas == null || lineas.size() < 2) {
            throw new ReglaNegocioException("Indique al menos dos líneas contables", "lineas");
        }
        AsientoContable asiento = new AsientoContable(asientos.siguienteNumero(), usuario, fecha, glosa, referencia, tipo);
        for (LineaContable linea : lineas) {
            if (linea == null) {
                throw new ReglaNegocioException("La línea contable no puede ser nula", "lineas");
            }
            asiento.agregarLinea(linea.idCuentaContable(), linea.debe(), linea.haber());
        }
        guardar(asiento);
        return asiento;
    }

    private void guardar(AsientoContable asiento) {
        if (!asiento.estaCuadrado()) {
            throw new ReglaNegocioException("El Debe y el Haber deben sumar el mismo importe positivo", "lineas");
        }
        exigirDiaAbierto(asiento.getFechaHora().toLocalDate(), false);
        Set<Integer> cuentas = asiento.getLineas().stream()
                .map(DetalleAsiento::getIdCuentaContable).collect(Collectors.toSet());
        if (!asientos.cuentasActivas(cuentas)) {
            throw new ReglaNegocioException("Verifique que todas las cuentas contables existan y estén activas", "lineas");
        }
        asientos.insertar(asiento);
        auditoria.registrar(asiento.getIdUsuario(), LocalDateTime.now(), "CONTABILIDAD", asiento.getTipoAsiento().name(),
                "AsientoContable", asiento.getIdAsiento(), null, "Asiento=" + asiento.getNumeroAsiento()
                        + ", Debe=" + asiento.totalDebe() + ", Haber=" + asiento.totalHaber());
    }

    private void exigirDiaAbierto(LocalDate fecha, boolean paraCierre) {
        if (asientos.diaCerrado(fecha, paraCierre)) {
            throw new ReglaNegocioException("La jornada contable ya está cerrada", "fecha");
        }
    }
}
