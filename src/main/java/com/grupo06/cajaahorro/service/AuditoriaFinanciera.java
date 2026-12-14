package com.grupo06.cajaahorro.service;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.grupo06.cajaahorro.repository.AuditoriaRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuditoriaFinanciera {

    private final AuditoriaRepository bitacora;

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrar(Integer idUsuario, LocalDateTime fechaHora, String modulo, String accion,
                          String entidad, Long idRegistro, String previo, String nuevo) {
        bitacora.insertar(idUsuario, fechaHora, modulo, accion, entidad, idRegistro, previo, nuevo);
    }
}
