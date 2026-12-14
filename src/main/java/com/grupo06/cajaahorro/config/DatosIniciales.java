package com.grupo06.cajaahorro.config;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.grupo06.cajaahorro.dto.validacion.PoliticaClave;
import com.grupo06.cajaahorro.model.EstadoRegistro;
import com.grupo06.cajaahorro.model.EstadoUsuario;
import com.grupo06.cajaahorro.model.Parametro;
import com.grupo06.cajaahorro.model.Perfil;
import com.grupo06.cajaahorro.model.PlanCuentas;
import com.grupo06.cajaahorro.model.TipoAportacion;
import com.grupo06.cajaahorro.model.Usuario;
import com.grupo06.cajaahorro.repository.ParametroRepository;
import com.grupo06.cajaahorro.repository.PerfilRepository;
import com.grupo06.cajaahorro.repository.PlanCuentasRepository;
import com.grupo06.cajaahorro.repository.TipoAportacionRepository;
import com.grupo06.cajaahorro.repository.UsuarioRepository;

/**
 * Carga inicial al arrancar. Cada bloque solo se ejecuta si su tabla está vacía, así que reiniciar
 * la aplicación no duplica ni sobrescribe nada.
 * - Siempre: los 5 perfiles base y el usuario "admin" (sin ellos nadie podría iniciar sesión).
 * - Solo con app.datos-demo=true (desarrollo): un usuario de prueba por perfil, un plan de cuentas
 *   mínimo, los 7 parámetros y 3 tipos de aportación (ver DatosDemo).
 */
@Component
public class DatosIniciales implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DatosIniciales.class);
    private static final String ADMIN = "admin";
    static final List<String> USUARIOS_DEMO = List.of("cajero", "comite", "contador", "gerente");

    private final PerfilRepository perfilRepository;
    private final UsuarioRepository usuarioRepository;
    private final PlanCuentasRepository planCuentasRepository;
    private final ParametroRepository parametroRepository;
    private final TipoAportacionRepository tipoAportacionRepository;
    private final PasswordEncoder passwordEncoder;
    private final Environment entorno;
    private final String claveAdmin;
    private final boolean datosDemo;
    private final String claveDemo;

    public DatosIniciales(PerfilRepository perfilRepository, UsuarioRepository usuarioRepository,
                          PlanCuentasRepository planCuentasRepository, ParametroRepository parametroRepository,
                          TipoAportacionRepository tipoAportacionRepository, PasswordEncoder passwordEncoder,
                          Environment entorno,
                          @Value("${app.admin.clave-inicial:}") String claveAdmin,
                          @Value("${app.datos-demo:false}") boolean datosDemo,
                          @Value("${app.datos-demo.clave:Demo2026}") String claveDemo) {
        this.perfilRepository = perfilRepository;
        this.usuarioRepository = usuarioRepository;
        this.planCuentasRepository = planCuentasRepository;
        this.parametroRepository = parametroRepository;
        this.tipoAportacionRepository = tipoAportacionRepository;
        this.passwordEncoder = passwordEncoder;
        this.entorno = entorno;
        this.claveAdmin = claveAdmin;
        this.datosDemo = datosDemo;
        this.claveDemo = claveDemo;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (entorno.matchesProfiles(ValidadorEntorno.PERFIL_PRODUCCION)) {
            rechazarCuentasDeEjemplo();
        }
        cargarPerfiles();
        if (usuarioRepository.count() == 0) {
            if (!claveAdmin.matches(PoliticaClave.PATRON)) {
                throw new IllegalStateException("Defina ADMIN_CLAVE (8 caracteres o más, con letras y números) "
                        + "para crear el usuario administrador inicial");
            }
            crearUsuario(ADMIN, "Administrador del Sistema", "0100000009", PerfilesBase.ADMINISTRADOR, claveAdmin);
            log.info("Usuario 'admin' creado. Cambie su clave inicial con POST /api/auth/cambiar-clave");
            if (datosDemo) {
                crearUsuario("cajero", "Cajero de Prueba", "0100000017", PerfilesBase.CAJERO, claveDemo);
                crearUsuario("comite", "Comité de Prueba", "0100000025", PerfilesBase.COMITE_CREDITO, claveDemo);
                crearUsuario("contador", "Contador de Prueba", "0100000033", PerfilesBase.CONTADOR, claveDemo);
                crearUsuario("gerente", "Gerencia de Prueba", "0100000041", PerfilesBase.GERENCIA, claveDemo);
                log.info("Usuarios de prueba creados (solo desarrollo): cajero, comite, contador, gerente");
            }
        }
        if (datosDemo) {
            cargarPlanCuentas();
            cargarParametros();
            cargarTiposAportacion();
        }
    }

    /**
     * DATOS_DEMO=false evita crear los usuarios de prueba, pero no borra los que ya existan si se
     * reutiliza una base de desarrollo. En producción no se arranca mientras alguno siga activo con
     * la clave publicada en el repositorio.
     */
    void rechazarCuentasDeEjemplo() {
        Map<String, String> clavesPublicas = new HashMap<>();
        clavesPublicas.put(ADMIN, ValidadorEntorno.CLAVE_ADMIN_EJEMPLO);
        USUARIOS_DEMO.forEach(u -> clavesPublicas.put(u, claveDemo));
        List<String> expuestos = clavesPublicas.entrySet().stream()
                .filter(e -> usuarioRepository.findByNombreUsuario(e.getKey())
                        .filter(u -> u.getEstado() == EstadoUsuario.ACTIVO)
                        .filter(u -> passwordEncoder.matches(e.getValue(), u.getClaveHash()))
                        .isPresent())
                .map(Map.Entry::getKey)
                .sorted()
                .toList();
        if (!expuestos.isEmpty()) {
            throw new IllegalStateException("Configuración insegura para producción: los usuarios " + expuestos
                    + " siguen activos con la clave de ejemplo del repositorio. Cambie su clave o desactívelos, "
                    + "o use una base de datos nueva");
        }
    }

    private void cargarPerfiles() {
        if (perfilRepository.count() > 0) {
            return;
        }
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

    private void cargarPlanCuentas() {
        if (planCuentasRepository.count() > 0) {
            return;
        }
        Map<String, PlanCuentas> porCodigo = new HashMap<>();
        for (DatosDemo.Cuenta d : DatosDemo.PLAN_CUENTAS) {
            PlanCuentas padre = d.codigoPadre() == null ? null : porCodigo.get(d.codigoPadre());
            PlanCuentas c = new PlanCuentas();
            c.setCodigo(d.codigo());
            c.setNombre(d.nombre());
            c.setPadre(padre);
            c.setNivel((short) (padre == null ? 1 : padre.getNivel() + 1));
            c.setNaturaleza(d.naturaleza());
            c.setContrapartida(d.contrapartida() == null ? null : porCodigo.get(d.contrapartida()));
            c.setEstado(EstadoRegistro.ACTIVO);
            porCodigo.put(d.codigo(), planCuentasRepository.save(c));
        }
        log.info("Plan de cuentas de ejemplo creado ({} cuentas)", porCodigo.size());
    }

    /** Vigentes desde el 1 de enero, para que desde Swagger se pueda registrar un cambio que rija hoy. */
    private void cargarParametros() {
        if (parametroRepository.count() > 0) {
            return;
        }
        Integer idAdmin = usuarioRepository.findByNombreUsuario(ADMIN).map(Usuario::getIdUsuario).orElse(null);
        if (idAdmin == null) {
            log.warn("No se cargaron parámetros de ejemplo: no existe el usuario admin");
            return;
        }
        LocalDate desde = LocalDate.now().withDayOfYear(1);
        DatosDemo.PARAMETROS.forEach(v -> {
            Parametro p = new Parametro();
            p.setCodigo(v.codigo().name());
            p.setNombre(v.codigo().getNombre());
            p.setValor(v.valor());
            p.setFechaVigencia(desde);
            p.setIdUsuario(idAdmin);
            parametroRepository.save(p);
        });
        log.info("Parámetros de ejemplo creados, vigentes desde {}", desde);
    }

    private void cargarTiposAportacion() {
        if (tipoAportacionRepository.count() > 0) {
            return;
        }
        DatosDemo.TIPOS_APORTACION.forEach(d -> {
            PlanCuentas cuenta = planCuentasRepository.findByCodigo(d.codigoCuenta()).orElse(null);
            if (cuenta == null) {
                log.warn("No se creó el tipo '{}': no existe la cuenta {}", d.nombre(), d.codigoCuenta());
                return;
            }
            TipoAportacion t = new TipoAportacion();
            t.setNombre(d.nombre());
            t.setCategoria(d.categoria());
            t.setPeriodicidad(d.periodicidad());
            t.setMontoMinimo(d.monto());
            t.setEsMontoFijo(d.fijo());
            t.setPermiteRetiro(d.permiteRetiro());
            t.setCuentaContable(cuenta);
            t.setEstado(EstadoRegistro.ACTIVO);
            tipoAportacionRepository.save(t);
        });
        log.info("Tipos de aportación de ejemplo creados");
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
