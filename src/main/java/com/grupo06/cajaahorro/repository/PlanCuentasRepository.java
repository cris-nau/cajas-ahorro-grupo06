package com.grupo06.cajaahorro.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.PlanCuentas;

public interface PlanCuentasRepository extends JpaRepository<PlanCuentas, Integer> {

    boolean existsByCodigo(String codigo);

    Optional<PlanCuentas> findByCodigo(String codigo);

    List<PlanCuentas> findAllByOrderByCodigoAsc();

    boolean existsByPadreIdCuentaContable(Integer idPadre);

    boolean existsByPadreIdCuentaContableAndEstado(Integer idPadre, EstadoRegistro estado);

    /** Otras cuentas la usan como contrapartida. */
    boolean existsByContrapartidaIdCuentaContable(Integer idCuenta);

    boolean existsByContrapartidaIdCuentaContableAndEstado(Integer idCuenta, EstadoRegistro estado);

    /** La cuenta ya aparece en el Libro Diario (RF-003: no se borra ni se recodifica). */
    @Query(value = "SELECT EXISTS (SELECT 1 FROM detalleasiento WHERE id_cuenta_contable = :id)", nativeQuery = true)
    boolean tieneAsientos(@Param("id") Integer idCuenta);
}
