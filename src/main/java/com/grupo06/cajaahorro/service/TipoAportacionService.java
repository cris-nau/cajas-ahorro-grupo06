package com.grupo06.cajaahorro.service;

import java.math.RoundingMode;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.grupo06.cajaahorro.dto.CambioEstadoRegistroRequest;
import com.grupo06.cajaahorro.dto.TipoAportacionRequest;
import com.grupo06.cajaahorro.dto.TipoAportacionResponse;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.CategoriaAportacion;
import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.Naturaleza;
import com.grupo06.cajaahorro.model.Periodicidad;
import com.grupo06.cajaahorro.model.PlanCuentas;
import com.grupo06.cajaahorro.model.TipoAportacion;
import com.grupo06.cajaahorro.repository.PlanCuentasRepository;
import com.grupo06.cajaahorro.repository.TipoAportacionRepository;

/**
 * Catálogo de tipos de aportación (RF-007). Un tipo inactivo deja de ofrecerse en ventanilla pero
 * no se borra, para conservar su historial en los reportes.
 */
@Service
public class TipoAportacionService {

    private static final String ENTIDAD = "TipoAportacion";
    /** Las aportaciones son capital social (patrimonio); la cuota de ingreso puede registrarse como ingreso. */
    private static final Set<Naturaleza> NATURALEZAS_VALIDAS = EnumSet.of(Naturaleza.PATRIMONIO, Naturaleza.INGRESO);

    private final TipoAportacionRepository repository;
    private final PlanCuentasService planCuentasService;
    private final PlanCuentasRepository planCuentasRepository;
    private final BitacoraService bitacora;

    public TipoAportacionService(TipoAportacionRepository repository, PlanCuentasService planCuentasService,
                                 PlanCuentasRepository planCuentasRepository, BitacoraService bitacora) {
        this.repository = repository;
        this.planCuentasService = planCuentasService;
        this.planCuentasRepository = planCuentasRepository;
        this.bitacora = bitacora;
    }

    @Transactional
    public TipoAportacionResponse crear(TipoAportacionRequest req) {
        String nombre = req.nombre().trim();
        if (repository.existsByNombreIgnoreCase(nombre)) {
            throw new ReglaNegocioException("Ya existe un tipo de aportación con ese nombre", "nombre");
        }
        TipoAportacion tipo = new TipoAportacion();
        copiarDatos(req, tipo, nombre);
        tipo.setCuentaContable(cuentaValida(req.idCuentaContable()));
        tipo.setEstado(EstadoRegistro.ACTIVO);
        TipoAportacionResponse creado = TipoAportacionResponse.desde(repository.save(tipo));
        bitacora.registrar("CONFIGURACION", "CREAR_TIPO_APORTACION", ENTIDAD, creado.idTipoAportacion(), null, creado);
        return creado;
    }

    /** soloActivos = true es la lista que se ofrece en ventanilla. */
    @Transactional(readOnly = true)
    public List<TipoAportacionResponse> listar(boolean soloActivos) {
        List<TipoAportacion> tipos = soloActivos
                ? repository.findByEstadoOrderByNombreAsc(EstadoRegistro.ACTIVO)
                : repository.findAllByOrderByNombreAsc();
        return tipos.stream().map(TipoAportacionResponse::desde).toList();
    }

    @Transactional(readOnly = true)
    public TipoAportacionResponse buscarPorId(Integer id) {
        return TipoAportacionResponse.desde(obtener(id));
    }

    /** Los cambios aplican a las aportaciones nuevas; las ya registradas no se modifican. */
    @Transactional
    public TipoAportacionResponse actualizar(Integer id, TipoAportacionRequest req) {
        TipoAportacion tipo = obtener(id);
        String nombre = req.nombre().trim();
        if (!tipo.getNombre().equalsIgnoreCase(nombre) && repository.existsByNombreIgnoreCase(nombre)) {
            throw new ReglaNegocioException("Ya existe un tipo de aportación con ese nombre", "nombre");
        }
        boolean cambiaCuenta = !tipo.getCuentaContable().getIdCuentaContable().equals(req.idCuentaContable());
        if (cambiaCuenta && repository.tieneMovimientos(id)) {
            throw new ReglaNegocioException("El tipo ya tiene aportaciones registradas: no se puede cambiar su "
                    + "cuenta contable. Cree un tipo nuevo e inactive este", "idCuentaContable");
        }
        TipoAportacionResponse previo = TipoAportacionResponse.desde(tipo);
        copiarDatos(req, tipo, nombre);
        if (cambiaCuenta) {
            tipo.setCuentaContable(cuentaValida(req.idCuentaContable()));
        }
        TipoAportacionResponse nuevo = TipoAportacionResponse.desde(tipo);
        bitacora.registrar("CONFIGURACION", "EDITAR_TIPO_APORTACION", ENTIDAD, id, previo, nuevo);
        return nuevo;
    }

    @Transactional
    public TipoAportacionResponse cambiarEstado(Integer id, CambioEstadoRegistroRequest req) {
        TipoAportacion tipo = obtener(id);
        if (req.estado() == EstadoRegistro.ACTIVO
                && tipo.getCuentaContable().getEstado() != EstadoRegistro.ACTIVO) {
            throw new ReglaNegocioException("La cuenta contable del tipo está inactiva: actívela o asigne otra", "estado");
        }
        EstadoRegistro previo = tipo.getEstado();
        tipo.setEstado(req.estado());
        bitacora.registrar("CONFIGURACION", "ESTADO_TIPO_APORTACION", ENTIDAD, id, previo.name(), req.estado().name());
        return TipoAportacionResponse.desde(tipo);
    }

    @Transactional(readOnly = true)
    public TipoAportacion obtener(Integer id) {
        return repository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe un tipo de aportación con id " + id));
    }

    private void copiarDatos(TipoAportacionRequest req, TipoAportacion tipo, String nombre) {
        validarPeriodicidad(req.categoria(), req.periodicidad());
        if (req.esMontoFijo() && req.montoMinimo().signum() == 0) {
            throw new ReglaNegocioException("Un tipo de monto fijo necesita un monto mayor que cero", "montoMinimo");
        }
        tipo.setNombre(nombre);
        tipo.setCategoria(req.categoria());
        tipo.setPeriodicidad(req.periodicidad());
        tipo.setMontoMinimo(req.montoMinimo().setScale(2, RoundingMode.UNNECESSARY));
        tipo.setEsMontoFijo(req.esMontoFijo());
        tipo.setPermiteRetiro(req.permiteRetiro());
    }

    /** La cuota de ingreso se paga una vez; la ordinaria es periódica; la extraordinaria es única o eventual. */
    private void validarPeriodicidad(CategoriaAportacion categoria, Periodicidad periodicidad) {
        boolean valida = switch (categoria) {
            case INGRESO -> periodicidad == Periodicidad.UNICA;
            case ORDINARIA -> periodicidad.esPeriodica();
            case EXTRAORDINARIA -> !periodicidad.esPeriodica();
        };
        if (!valida) {
            String esperado = switch (categoria) {
                case INGRESO -> "UNICA";
                case ORDINARIA -> "MENSUAL, TRIMESTRAL, SEMESTRAL o ANUAL";
                case EXTRAORDINARIA -> "UNICA o EVENTUAL";
            };
            throw new ReglaNegocioException("Para la categoría " + categoria + " la periodicidad debe ser " + esperado,
                    "periodicidad");
        }
    }

    /**
     * La cuenta debe estar activa, ser de último nivel (sin subcuentas), de Patrimonio o Ingresos y tener
     * contrapartida, porque el asiento automático del depósito usa ambas (RF-010, RF-018).
     */
    private PlanCuentas cuentaValida(Integer idCuenta) {
        PlanCuentas cuenta = planCuentasService.obtener(idCuenta);
        if (cuenta.getEstado() != EstadoRegistro.ACTIVO) {
            throw new ReglaNegocioException("La cuenta contable está inactiva", "idCuentaContable");
        }
        if (planCuentasRepository.existsByPadreIdCuentaContable(idCuenta)) {
            throw new ReglaNegocioException(
                    "Use una cuenta de último nivel: la cuenta " + cuenta.getCodigo() + " tiene subcuentas", "idCuentaContable");
        }
        if (!NATURALEZAS_VALIDAS.contains(cuenta.getNaturaleza())) {
            throw new ReglaNegocioException(
                    "La cuenta de una aportación debe ser de Patrimonio o de Ingresos", "idCuentaContable");
        }
        if (cuenta.getContrapartida() == null) {
            throw new ReglaNegocioException("La cuenta " + cuenta.getCodigo()
                    + " no tiene contrapartida configurada en el plan de cuentas", "idCuentaContable");
        }
        return cuenta;
    }
}
