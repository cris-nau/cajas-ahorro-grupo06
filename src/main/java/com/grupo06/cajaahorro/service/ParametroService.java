package com.grupo06.cajaahorro.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.grupo06.cajaahorro.dto.ParametroRequest;
import com.grupo06.cajaahorro.dto.ParametroResponse;
import com.grupo06.cajaahorro.dto.ParametroVigenteResponse;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.CodigoParametro;
import com.grupo06.cajaahorro.model.Parametro;
import com.grupo06.cajaahorro.repository.ParametroRepository;

/**
 * Parámetros versionados por fecha de vigencia (RF-004, AD-05). Un cambio nunca edita una versión
 * que ya rige: crea otra fila. Así, al subir la tasa, los créditos nuevos toman el valor nuevo y los
 * anteriores conservan el suyo. Cada cambio queda en bitácora con el valor anterior y el nuevo.
 */
@Service
public class ParametroService {

    private final ParametroRepository repository;
    private final BitacoraService bitacora;
    private final UsuarioActual usuarioActual;

    public ParametroService(ParametroRepository repository, BitacoraService bitacora, UsuarioActual usuarioActual) {
        this.repository = repository;
        this.bitacora = bitacora;
        this.usuarioActual = usuarioActual;
    }

    /**
     * Registra un valor nuevo desde la fecha de vigencia indicada (hoy si no se indica).
     * Si ya había un cambio programado para esa misma fecha futura, se corrige ese cambio.
     */
    @Transactional
    public ParametroResponse registrar(ParametroRequest req) {
        CodigoParametro codigo = req.codigo();
        LocalDate hoy = LocalDate.now();
        LocalDate desde = req.fechaVigencia() != null ? req.fechaVigencia() : hoy;
        if (desde.isBefore(hoy)) {
            throw new ReglaNegocioException(
                    "La fecha de vigencia no puede ser anterior a hoy: los cambios no son retroactivos", "fechaVigencia");
        }
        String motivo = codigo.validar(req.valor());
        if (motivo != null) {
            throw new ReglaNegocioException(motivo, "valor");
        }

        Optional<Parametro> mismaFecha = repository.findByCodigoAndFechaVigencia(codigo.name(), desde);
        if (mismaFecha.isPresent() && !desde.isAfter(hoy)) {
            throw new ReglaNegocioException("Ya se registró un valor que rige desde hoy y pudo usarse en operaciones. "
                    + "Programe el cambio desde mañana", "fechaVigencia");
        }
        Optional<Parametro> anterior = mismaFecha.isPresent() ? mismaFecha : vigenteEn(codigo, desde);
        if (anterior.isPresent() && anterior.get().getValor().compareTo(req.valor()) == 0) {
            throw new ReglaNegocioException("El valor es igual al que ya rige en esa fecha", "valor");
        }
        ParametroResponse previo = anterior.map(ParametroResponse::desde).orElse(null);

        Parametro version = mismaFecha.orElseGet(Parametro::new);
        version.setCodigo(codigo.name());
        version.setNombre(codigo.getNombre());
        version.setValor(req.valor());
        version.setFechaVigencia(desde);
        version.setIdUsuario(usuarioActual.id());
        ParametroResponse nuevo = ParametroResponse.desde(repository.save(version));

        bitacora.registrar("CONFIGURACION", mismaFecha.isPresent() ? "CORREGIR_CAMBIO_PROGRAMADO" : "CAMBIAR_PARAMETRO",
                "Parametro", nuevo.idParametro(), previo, nuevo);
        return nuevo;
    }

    /** Todos los parámetros con el valor que rige en la fecha indicada. */
    @Transactional(readOnly = true)
    public List<ParametroVigenteResponse> listarVigentes(LocalDate fecha) {
        LocalDate dia = fecha != null ? fecha : LocalDate.now();
        return Arrays.stream(CodigoParametro.values()).map(c -> vigenteConProximo(c, dia)).toList();
    }

    @Transactional(readOnly = true)
    public ParametroVigenteResponse vigente(CodigoParametro codigo, LocalDate fecha) {
        LocalDate dia = fecha != null ? fecha : LocalDate.now();
        ParametroVigenteResponse r = vigenteConProximo(codigo, dia);
        if (r.valor() == null) {
            throw new RecursoNoEncontradoException("El parámetro " + codigo + " no tiene un valor vigente al " + dia);
        }
        return r;
    }

    /** Todas las versiones, de la más reciente a la más antigua. */
    @Transactional(readOnly = true)
    public List<ParametroResponse> historial(CodigoParametro codigo) {
        return repository.findByCodigoOrderByFechaVigenciaDesc(codigo.name()).stream()
                .map(ParametroResponse::desde).toList();
    }

    /**
     * Para los demás módulos (créditos, movimientos): valor que rige en la fecha de la operación.
     * Responde 409 si el parámetro no está configurado, en vez de usar un valor por defecto.
     */
    @Transactional(readOnly = true)
    public BigDecimal valorVigente(CodigoParametro codigo, LocalDate fecha) {
        return vigenteEn(codigo, fecha).map(Parametro::getValor)
                .orElseThrow(() -> new ReglaNegocioException("El parámetro " + codigo.getNombre()
                        + " no está configurado. Solicite al administrador que lo registre"));
    }

    private Optional<Parametro> vigenteEn(CodigoParametro codigo, LocalDate fecha) {
        return repository.findFirstByCodigoAndFechaVigenciaLessThanEqualOrderByFechaVigenciaDesc(codigo.name(), fecha);
    }

    private ParametroVigenteResponse vigenteConProximo(CodigoParametro codigo, LocalDate dia) {
        Optional<Parametro> actual = vigenteEn(codigo, dia);
        Optional<Parametro> proximo = repository
                .findFirstByCodigoAndFechaVigenciaAfterOrderByFechaVigenciaAsc(codigo.name(), dia);
        return new ParametroVigenteResponse(codigo, codigo.getNombre(), codigo.getUnidad(),
                actual.map(Parametro::getValor).orElse(null),
                actual.map(Parametro::getFechaVigencia).orElse(null),
                proximo.map(Parametro::getValor).orElse(null),
                proximo.map(Parametro::getFechaVigencia).orElse(null));
    }
}
