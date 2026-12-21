package com.grupo06.cajaahorro.service;

import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.grupo06.cajaahorro.dto.CredencialSocioResponse;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.EstadoSocio;
import com.grupo06.cajaahorro.model.Socio;
import com.grupo06.cajaahorro.repository.SocioRepository;

/**
 * Emite la credencial con la que el socio consulta su saldo por el servicio web (RF-012, RNF-SEG-05).
 * La emite el personal de ventanilla después de identificar al socio; solo sirve para su propia consulta.
 */
@Service
public class CredencialSocioService {

    private final SocioRepository socios;
    private final TokenService tokens;
    private final BitacoraService bitacora;

    public CredencialSocioService(SocioRepository socios, TokenService tokens, BitacoraService bitacora) {
        this.socios = socios;
        this.tokens = tokens;
        this.bitacora = bitacora;
    }

    @Transactional
    public CredencialSocioResponse emitir(Integer idSocio) {
        Socio socio = socios.findById(idSocio)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el socio con id " + idSocio));
        if (socio.getEstado() != EstadoSocio.ACTIVO) {
            throw new ReglaNegocioException("Solo un socio activo puede recibir una credencial de consulta");
        }
        TokenService.TokenEmitido emitido = tokens.emitirSocio(socio);
        // El token no se guarda en la bitácora: quien lo leyera podría usarlo.
        bitacora.registrar("SOCIOS", "EMITIR_CREDENCIAL_CONSULTA", "Socio", socio.getIdSocio(), null,
                Map.of("expiraEn", emitido.expiraEn().toString()));
        return new CredencialSocioResponse(socio.getIdSocio(), socio.getCedula(), emitido.valor(), emitido.expiraEn());
    }
}
