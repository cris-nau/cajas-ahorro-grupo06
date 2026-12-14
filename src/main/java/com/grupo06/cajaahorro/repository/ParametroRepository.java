package com.grupo06.cajaahorro.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.grupo06.cajaahorro.model.Parametro;

public interface ParametroRepository extends JpaRepository<Parametro, Integer> {

    /** Versión vigente en una fecha: la de fecha de vigencia más reciente que no sea futura (AD-05). */
    Optional<Parametro> findFirstByCodigoAndFechaVigenciaLessThanEqualOrderByFechaVigenciaDesc(
            String codigo, LocalDate fecha);

    /** Próximo cambio programado después de una fecha. */
    Optional<Parametro> findFirstByCodigoAndFechaVigenciaAfterOrderByFechaVigenciaAsc(String codigo, LocalDate fecha);

    Optional<Parametro> findByCodigoAndFechaVigencia(String codigo, LocalDate fechaVigencia);

    List<Parametro> findByCodigoOrderByFechaVigenciaDesc(String codigo);
}
