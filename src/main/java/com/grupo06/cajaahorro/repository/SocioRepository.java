package com.grupo06.cajaahorro.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.grupo06.cajaahorro.model.Socio;

public interface SocioRepository extends JpaRepository<Socio, Integer> {

    /** Busca en socios activos e inactivos (RF-005). */
    boolean existsByCedula(String cedula);

    Optional<Socio> findByCedula(String cedula);

    /** Búsqueda por apellidos para ventanilla (RNF-USA-02). */
    List<Socio> findByApellidosContainingIgnoreCaseOrderByApellidosAsc(String apellidos);
}
