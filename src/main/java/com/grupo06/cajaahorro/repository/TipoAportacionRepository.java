package com.grupo06.cajaahorro.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.TipoAportacion;

public interface TipoAportacionRepository extends JpaRepository<TipoAportacion, Integer> {

    boolean existsByNombreIgnoreCase(String nombre);

    List<TipoAportacion> findAllByOrderByNombreAsc();

    List<TipoAportacion> findByEstadoOrderByNombreAsc(EstadoRegistro estado);

    boolean existsByCuentaContableIdCuentaContable(Integer idCuentaContable);

    boolean existsByCuentaContableIdCuentaContableAndEstado(Integer idCuentaContable, EstadoRegistro estado);

    /** El tipo ya se usó en depósitos o retiros: su cuenta contable no se cambia para no romper el historial. */
    @Query(value = "SELECT EXISTS (SELECT 1 FROM movimiento WHERE id_tipo_aportacion = :id)", nativeQuery = true)
    boolean tieneMovimientos(@Param("id") Integer idTipoAportacion);
}
