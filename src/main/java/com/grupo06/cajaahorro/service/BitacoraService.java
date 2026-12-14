package com.grupo06.cajaahorro.service;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.grupo06.cajaahorro.model.BitacoraAuditoria;
import com.grupo06.cajaahorro.repository.BitacoraAuditoriaRepository;

import tools.jackson.databind.json.JsonMapper;

/**
 * Servicio único de bitácora (RNF-SEG-03). Solo inserta; se ejecuta dentro de la transacción
 * de quien lo llama, así que si la operación se revierte su registro de auditoría también.
 */
@Service
public class BitacoraService {

    private final BitacoraAuditoriaRepository repository;
    private final UsuarioActual usuarioActual;
    private final JsonMapper json;

    public BitacoraService(BitacoraAuditoriaRepository repository, UsuarioActual usuarioActual, JsonMapper json) {
        this.repository = repository;
        this.usuarioActual = usuarioActual;
        this.json = json;
    }

    /** Registra una acción hecha por el usuario autenticado. Previo y nuevo se guardan en JSON. */
    @Transactional
    public void registrar(String modulo, String accion, String entidad, Number idRegistro,
                          Object previo, Object nuevo) {
        registrarComo(usuarioActual.id(), modulo, accion, entidad, idRegistro, previo, nuevo);
    }

    /** Para acciones sin sesión abierta, como el bloqueo por intentos fallidos en el login. */
    @Transactional
    public void registrarComo(Integer idUsuario, String modulo, String accion, String entidad, Number idRegistro,
                              Object previo, Object nuevo) {
        BitacoraAuditoria b = new BitacoraAuditoria();
        b.setIdUsuario(idUsuario);
        b.setFechaHora(LocalDateTime.now());
        b.setModulo(modulo);
        b.setAccion(accion);
        b.setEntidadAfectada(entidad);
        b.setIdRegistroAfectado(idRegistro == null ? null : idRegistro.longValue());
        b.setValorPrevio(aJson(previo));
        b.setValorNuevo(aJson(nuevo));
        repository.save(b);
    }

    private String aJson(Object valor) {
        if (valor == null) {
            return null;
        }
        return valor instanceof String s ? s : json.writeValueAsString(valor);
    }
}
