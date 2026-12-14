package com.grupo06.cajaahorro.config;

import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.EstadoUsuario;
import com.grupo06.cajaahorro.model.Perfil;
import com.grupo06.cajaahorro.model.Usuario;
import com.grupo06.cajaahorro.repository.PerfilRepository;
import com.grupo06.cajaahorro.repository.UsuarioRepository;

/**
 * Carga inicial al arrancar con la base vacía:
 * - Siempre: los 5 perfiles base y el usuario "admin" (sin él nadie podría iniciar sesión).
 * - Solo si app.datos-demo=true (desarrollo): un usuario de prueba por cada perfil.
 * Si ya existen datos no toca nada.
 */
@Component
public class DatosIniciales implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DatosIniciales.class);

    private final PerfilRepository perfilRepository;
    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final String claveAdmin;
    private final boolean datosDemo;
    private final String claveDemo;

    public DatosIniciales(PerfilRepository perfilRepository, UsuarioRepository usuarioRepository,
                          PasswordEncoder passwordEncoder,
                          @Value("${app.admin.clave-inicial}") String claveAdmin,
                          @Value("${app.datos-demo:false}") boolean datosDemo,
                          @Value("${app.datos-demo.clave:Demo2026}") String claveDemo) {
        this.perfilRepository = perfilRepository;
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.claveAdmin = claveAdmin;
        this.datosDemo = datosDemo;
        this.claveDemo = claveDemo;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (perfilRepository.count() == 0) {
            PerfilesBase.TODOS.forEach(d -> {
                Perfil p = new Perfil();
                p.setNombre(d.nombre());
                p.setDescripcion(d.descripcion());
                p.asignarMatriz(d.permisos());
                p.setEstado(EstadoRegistro.ACTIVO);
                perfilRepository.save(p);
            });
            log.info("Perfiles base creados");
        }
        if (usuarioRepository.count() == 0) {
            crearUsuario("admin", "Administrador del Sistema", "0100000009", PerfilesBase.ADMINISTRADOR, claveAdmin);
            log.info("Usuario 'admin' creado. Cambie su clave inicial con POST /api/auth/cambiar-clave");
            if (datosDemo) {
                crearUsuario("cajero", "Cajero de Prueba", "0100000017", PerfilesBase.CAJERO, claveDemo);
                crearUsuario("comite", "Comité de Prueba", "0100000025", PerfilesBase.COMITE_CREDITO, claveDemo);
                crearUsuario("contador", "Contador de Prueba", "0100000033", PerfilesBase.CONTADOR, claveDemo);
                crearUsuario("gerente", "Gerencia de Prueba", "0100000041", PerfilesBase.GERENCIA, claveDemo);
                log.info("Usuarios de prueba creados (solo desarrollo): cajero, comite, contador, gerente");
            }
        }
    }

    private void crearUsuario(String nombreUsuario, String nombres, String cedula, String perfil, String clave) {
        Usuario u = new Usuario();
        u.setNombreUsuario(nombreUsuario);
        u.setNombres(nombres);
        u.setCedula(cedula);
        u.setCorreo(nombreUsuario + "@cajaahorro.local");
        u.setPerfil(perfilRepository.findByNombreIgnoreCase(perfil).orElseThrow());
        u.setClaveHash(passwordEncoder.encode(clave));
        u.setEstado(EstadoUsuario.ACTIVO);
        u.setIntentosFallidos((short) 0);
        u.setFechaCreacion(LocalDateTime.now());
        usuarioRepository.save(u);
    }
}
