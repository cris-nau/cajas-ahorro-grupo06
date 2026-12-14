package com.grupo06.cajaahorro.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;

import com.grupo06.cajaahorro.model.Cuenta;

public interface CuentaRepository extends JpaRepository<Cuenta, Integer> {

    boolean existsByNumeroCuenta(String numeroCuenta);

    Optional<Cuenta> findByNumeroCuenta(String numeroCuenta);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Cuenta> findForUpdateByNumeroCuenta(String numeroCuenta);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Cuenta> findForUpdateByIdCuenta(Integer idCuenta);

    List<Cuenta> findBySocioIdSocioOrderByIdCuentaAsc(Integer idSocio);
}
