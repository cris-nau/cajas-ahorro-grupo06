package com.grupo06.cajaahorro.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.grupo06.cajaahorro.dto.CambioEstadoRegistroRequest;
import com.grupo06.cajaahorro.dto.PlanCuentasRequest;
import com.grupo06.cajaahorro.dto.PlanCuentasResponse;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.Naturaleza;
import com.grupo06.cajaahorro.model.PlanCuentas;
import com.grupo06.cajaahorro.repository.PlanCuentasRepository;
import com.grupo06.cajaahorro.repository.TipoAportacionRepository;

/**
 * Plan de cuentas jerárquico compatible con el CUC-SEPS (RF-003, RD-06). Una cuenta con asientos
 * no se borra, no se recodifica y no se mueve: solo se le cambia el nombre o la contrapartida,
 * o se inactiva.
 */
@Service
public class PlanCuentasService {

    private static final String ENTIDAD = "PlanCuentas";

    private final PlanCuentasRepository repository;
    private final TipoAportacionRepository tipoAportacionRepository;
    private final BitacoraService bitacora;

    public PlanCuentasService(PlanCuentasRepository repository, TipoAportacionRepository tipoAportacionRepository,
                              BitacoraService bitacora) {
        this.repository = repository;
        this.tipoAportacionRepository = tipoAportacionRepository;
        this.bitacora = bitacora;
    }

    @Transactional
    public PlanCuentasResponse crear(PlanCuentasRequest req) {
        if (repository.existsByCodigo(req.codigo())) {
            throw new ReglaNegocioException("Ya existe una cuenta con el código " + req.codigo(), "codigo");
        }
        PlanCuentas cuenta = new PlanCuentas();
        aplicarEstructura(cuenta, req);
        cuenta.setNombre(req.nombre().trim());
        cuenta.setContrapartida(resolverContrapartida(req.idContrapartida(), null));
        cuenta.setEstado(EstadoRegistro.ACTIVO);
        PlanCuentasResponse creada = PlanCuentasResponse.desde(repository.save(cuenta));
        bitacora.registrar("CONFIGURACION", "CREAR_CUENTA_CONTABLE", ENTIDAD, creada.idCuentaContable(), null, creada);
        return creada;
    }

    @Transactional(readOnly = true)
    public List<PlanCuentasResponse> listar(Naturaleza naturaleza, boolean soloActivas) {
        return repository.findAllByOrderByCodigoAsc().stream()
                .filter(c -> naturaleza == null || c.getNaturaleza() == naturaleza)
                .filter(c -> !soloActivas || c.getEstado() == EstadoRegistro.ACTIVO)
                .map(PlanCuentasResponse::desde)
                .toList();
    }

    /** Plan completo como árbol: cada cuenta de grupo con sus subcuentas anidadas. */
    @Transactional(readOnly = true)
    public List<PlanCuentasResponse> arbol() {
        List<PlanCuentas> todas = repository.findAllByOrderByCodigoAsc();
        Map<Integer, List<PlanCuentas>> hijasPorPadre = new HashMap<>();
        List<PlanCuentas> raices = new ArrayList<>();
        for (PlanCuentas c : todas) {
            if (c.getPadre() == null) {
                raices.add(c);
            } else {
                hijasPorPadre.computeIfAbsent(c.getPadre().getIdCuentaContable(), k -> new ArrayList<>()).add(c);
            }
        }
        return raices.stream().map(r -> nodo(r, hijasPorPadre)).toList();
    }

    @Transactional(readOnly = true)
    public PlanCuentasResponse buscarPorId(Integer id) {
        return PlanCuentasResponse.desde(obtener(id));
    }

    @Transactional
    public PlanCuentasResponse actualizar(Integer id, PlanCuentasRequest req) {
        PlanCuentas cuenta = obtener(id);
        PlanCuentasResponse previo = PlanCuentasResponse.desde(cuenta);

        Integer idPadreActual = cuenta.getPadre() != null ? cuenta.getPadre().getIdCuentaContable() : null;
        boolean cambiaEstructura = !cuenta.getCodigo().equals(req.codigo())
                || !Objects.equals(idPadreActual, req.idCuentaPadre())
                || (req.naturaleza() != null && req.naturaleza() != cuenta.getNaturaleza());
        if (cambiaEstructura) {
            if (repository.tieneAsientos(id)) {
                throw new ReglaNegocioException("La cuenta tiene asientos contables: no se puede recodificar, "
                        + "mover ni cambiar de naturaleza. Solo puede editar su nombre o su contrapartida", "codigo");
            }
            if (repository.existsByPadreIdCuentaContable(id)) {
                throw new ReglaNegocioException(
                        "La cuenta tiene subcuentas: no se puede recodificar, mover ni cambiar de naturaleza", "codigo");
            }
            if (!cuenta.getCodigo().equals(req.codigo()) && repository.existsByCodigo(req.codigo())) {
                throw new ReglaNegocioException("Ya existe una cuenta con el código " + req.codigo(), "codigo");
            }
            aplicarEstructura(cuenta, req);
        }
        cuenta.setNombre(req.nombre().trim());
        cuenta.setContrapartida(resolverContrapartida(req.idContrapartida(), id));

        PlanCuentasResponse nuevo = PlanCuentasResponse.desde(cuenta);
        bitacora.registrar("CONFIGURACION", "EDITAR_CUENTA_CONTABLE", ENTIDAD, id, previo, nuevo);
        return nuevo;
    }

    @Transactional
    public PlanCuentasResponse cambiarEstado(Integer id, CambioEstadoRegistroRequest req) {
        PlanCuentas cuenta = obtener(id);
        if (req.estado() == EstadoRegistro.INACTIVO) {
            if (repository.existsByPadreIdCuentaContableAndEstado(id, EstadoRegistro.ACTIVO)) {
                throw new ReglaNegocioException("Primero inactive las subcuentas activas de esta cuenta", "estado");
            }
            if (repository.existsByContrapartidaIdCuentaContableAndEstado(id, EstadoRegistro.ACTIVO)) {
                throw new ReglaNegocioException(
                        "La cuenta es contrapartida de otras cuentas activas: cambie esa contrapartida primero", "estado");
            }
            if (tipoAportacionRepository.existsByCuentaContableIdCuentaContableAndEstado(id, EstadoRegistro.ACTIVO)) {
                throw new ReglaNegocioException(
                        "La cuenta está asignada a un tipo de aportación activo", "estado");
            }
        } else if (cuenta.getPadre() != null && cuenta.getPadre().getEstado() != EstadoRegistro.ACTIVO) {
            throw new ReglaNegocioException("Primero active la cuenta padre " + cuenta.getPadre().getCodigo(), "estado");
        }
        EstadoRegistro previo = cuenta.getEstado();
        cuenta.setEstado(req.estado());
        bitacora.registrar("CONFIGURACION", "ESTADO_CUENTA_CONTABLE", ENTIDAD, id, previo.name(), req.estado().name());
        return PlanCuentasResponse.desde(cuenta);
    }

    /** Solo se borra una cuenta que nadie usa; en otro caso se debe inactivar. */
    @Transactional
    public void eliminar(Integer id) {
        PlanCuentas cuenta = obtener(id);
        String motivo = repository.tieneAsientos(id) ? "tiene asientos contables"
                : repository.existsByPadreIdCuentaContable(id) ? "tiene subcuentas"
                : repository.existsByContrapartidaIdCuentaContable(id) ? "es contrapartida de otras cuentas"
                : tipoAportacionRepository.existsByCuentaContableIdCuentaContable(id) ? "está asignada a un tipo de aportación"
                : null;
        if (motivo != null) {
            throw new ReglaNegocioException("No se puede eliminar la cuenta porque " + motivo + ". Puede inactivarla");
        }
        PlanCuentasResponse previo = PlanCuentasResponse.desde(cuenta);
        repository.delete(cuenta);
        bitacora.registrar("CONFIGURACION", "ELIMINAR_CUENTA_CONTABLE", ENTIDAD, id, previo, null);
    }

    /** Usado por tipos de aportación y por el módulo de movimientos. */
    @Transactional(readOnly = true)
    public PlanCuentas obtener(Integer id) {
        return repository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe una cuenta contable con id " + id));
    }

    /** Código, padre, nivel y naturaleza, con las reglas de jerarquía del CUC-SEPS. */
    private void aplicarEstructura(PlanCuentas cuenta, PlanCuentasRequest req) {
        String codigo = req.codigo();
        if (req.idCuentaPadre() == null) {
            if (codigo.length() != 1) {
                throw new ReglaNegocioException(
                        "Una cuenta de grupo (sin padre) tiene un código de un dígito, del 1 al 5", "codigo");
            }
            if (req.naturaleza() == null) {
                throw new ReglaNegocioException("La naturaleza es obligatoria en una cuenta de grupo", "naturaleza");
            }
            if (req.naturaleza().getDigitoCuc() != codigo.charAt(0)) {
                throw new ReglaNegocioException("Según el CUC-SEPS, el grupo " + codigo + " no corresponde a "
                        + req.naturaleza() + " (1 Activo, 2 Pasivo, 3 Patrimonio, 4 Gastos, 5 Ingresos)", "naturaleza");
            }
            cuenta.setPadre(null);
            cuenta.setNivel((short) 1);
            cuenta.setNaturaleza(req.naturaleza());
        } else {
            if (req.idCuentaPadre().equals(cuenta.getIdCuentaContable())) {
                throw new ReglaNegocioException("Una cuenta no puede ser su propio padre", "idCuentaPadre");
            }
            PlanCuentas padre = obtener(req.idCuentaPadre());
            if (padre.getEstado() != EstadoRegistro.ACTIVO) {
                throw new ReglaNegocioException("La cuenta padre está inactiva", "idCuentaPadre");
            }
            if (!codigo.startsWith(padre.getCodigo()) || codigo.length() <= padre.getCodigo().length()) {
                throw new ReglaNegocioException("El código de una subcuenta debe empezar con el código de su padre ("
                        + padre.getCodigo() + ") y ser más largo", "codigo");
            }
            if (req.naturaleza() != null && req.naturaleza() != padre.getNaturaleza()) {
                throw new ReglaNegocioException(
                        "Una subcuenta tiene la misma naturaleza que su padre: " + padre.getNaturaleza(), "naturaleza");
            }
            if (repository.tieneAsientos(padre.getIdCuentaContable())) {
                throw new ReglaNegocioException("La cuenta padre ya tiene asientos contables: "
                        + "no se le pueden agregar subcuentas", "idCuentaPadre");
            }
            // Las cuentas que reciben asientos automáticos deben seguir siendo de último nivel.
            if (repository.existsByContrapartidaIdCuentaContable(padre.getIdCuentaContable())) {
                throw new ReglaNegocioException("La cuenta " + padre.getCodigo() + " es contrapartida de otras cuentas: "
                        + "no se le pueden agregar subcuentas", "idCuentaPadre");
            }
            if (tipoAportacionRepository.existsByCuentaContableIdCuentaContable(padre.getIdCuentaContable())) {
                throw new ReglaNegocioException("La cuenta " + padre.getCodigo() + " está asignada a un tipo de "
                        + "aportación: no se le pueden agregar subcuentas", "idCuentaPadre");
            }
            cuenta.setPadre(padre);
            cuenta.setNivel((short) (padre.getNivel() + 1));
            cuenta.setNaturaleza(padre.getNaturaleza());
        }
        cuenta.setCodigo(codigo);
    }

    private PlanCuentas resolverContrapartida(Integer idContrapartida, Integer idPropio) {
        if (idContrapartida == null) {
            return null;
        }
        if (idContrapartida.equals(idPropio)) {
            throw new ReglaNegocioException("Una cuenta no puede ser su propia contrapartida", "idContrapartida");
        }
        PlanCuentas contrapartida = obtener(idContrapartida);
        if (contrapartida.getEstado() != EstadoRegistro.ACTIVO) {
            throw new ReglaNegocioException("La cuenta de contrapartida está inactiva", "idContrapartida");
        }
        if (repository.existsByPadreIdCuentaContable(idContrapartida)) {
            throw new ReglaNegocioException("La contrapartida debe ser una cuenta de último nivel: "
                    + contrapartida.getCodigo() + " tiene subcuentas", "idContrapartida");
        }
        return contrapartida;
    }

    private PlanCuentasResponse nodo(PlanCuentas c, Map<Integer, List<PlanCuentas>> hijasPorPadre) {
        List<PlanCuentasResponse> hijas = hijasPorPadre.getOrDefault(c.getIdCuentaContable(), List.of()).stream()
                .map(h -> nodo(h, hijasPorPadre)).toList();
        return PlanCuentasResponse.desde(c, hijas);
    }
}
