package com.grupo06.cajaahorro.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.grupo06.cajaahorro.model.Perfil;

public interface PerfilRepository extends JpaRepository<Perfil, Integer> {

    boolean existsByNombreIgnoreCase(String nombre);

    Optional<Perfil> findByNombreIgnoreCase(String nombre);
}
