package com.grupo06.cajaahorro.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.grupo06.cajaahorro.model.EstadoUsuario;
import com.grupo06.cajaahorro.model.Usuario;

public interface UsuarioRepository extends JpaRepository<Usuario, Integer> {

    Optional<Usuario> findByNombreUsuario(String nombreUsuario);

    boolean existsByNombreUsuario(String nombreUsuario);

    boolean existsByCorreo(String correo);

    boolean existsByCedula(String cedula);

    boolean existsByPerfilIdPerfilAndEstado(Integer idPerfil, EstadoUsuario estado);

    List<Usuario> findAllByOrderByNombreUsuarioAsc();
}
