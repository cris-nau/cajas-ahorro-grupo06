package com.grupo06.cajaahorro.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.grupo06.cajaahorro.dto.ConsultaSaldoRequest;
import com.grupo06.cajaahorro.dto.ConsultaSaldoResponse;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.repository.ConsultaSaldoRepository;

@Service
public class ServicioWebConsulta {

    private final AccesoFinanciero acceso;
    private final ConsultaSaldoRepository consultas;

    public ServicioWebConsulta(AccesoFinanciero acceso, ConsultaSaldoRepository consultas) {
        this.acceso = acceso;
        this.consultas = consultas;
    }

    @Transactional(readOnly = true)
    public ConsultaSaldoResponse consultar(ConsultaSaldoRequest req) {
        Integer idSocio = acceso.exigirTitular(req.cedula());
        return consultas.consultar(idSocio, req)
                .orElseThrow(() -> new RecursoNoEncontradoException("Cuenta no disponible"));
    }
}
