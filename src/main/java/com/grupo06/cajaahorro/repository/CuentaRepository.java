package com.grupo06.cajaahorro.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.grupo06.cajaahorro.model.Cuenta;

public interface CuentaRepository extends JpaRepository<Cuenta, Integer> {

    boolean existsByNumeroCuenta(String numeroCuenta);

    Optional<Cuenta> findByNumeroCuenta(String numeroCuenta);

    List<Cuenta> findBySocioIdSocioOrderByIdCuentaAsc(Integer idSocio);
}
