package com.grupo06.cajaahorro.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.grupo06.cajaahorro.model.EstadoUsuario;
import com.grupo06.cajaahorro.model.Usuario;

import jakarta.persistence.LockModeType;

public interface UsuarioRepository extends JpaRepository<Usuario, Integer> {

    Optional<Usuario> findByNombreUsuario(String nombreUsuario);

    /**
     * Para el login: bloquea la fila (SELECT ... FOR UPDATE) hasta terminar la transacción, así dos
     * intentos simultáneos no pueden leer el mismo contador y saltarse el límite de 5 (RNF-SEG-01).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM Usuario u WHERE u.nombreUsuario = :nombreUsuario")
    Optional<Usuario> buscarParaLogin(@Param("nombreUsuario") String nombreUsuario);

    boolean existsByNombreUsuario(String nombreUsuario);

    boolean existsByCorreo(String correo);

    boolean existsByCedula(String cedula);

    boolean existsByPerfilIdPerfilAndEstado(Integer idPerfil, EstadoUsuario estado);

    List<Usuario> findAllByOrderByNombreUsuarioAsc();
}
