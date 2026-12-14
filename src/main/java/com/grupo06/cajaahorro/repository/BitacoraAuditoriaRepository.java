package com.grupo06.cajaahorro.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.grupo06.cajaahorro.model.BitacoraAuditoria;

/** Solo se usa save() para insertar: la bitácora no se edita ni se borra (RNF-SEG-03). */
public interface BitacoraAuditoriaRepository extends JpaRepository<BitacoraAuditoria, Long> {
}
