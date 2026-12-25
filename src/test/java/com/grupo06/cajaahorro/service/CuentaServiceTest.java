package com.grupo06.cajaahorro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.grupo06.cajaahorro.dto.AperturaCuentaRequest;
import com.grupo06.cajaahorro.dto.CambioEstadoCuentaRequest;
import com.grupo06.cajaahorro.dto.CuentaResponse;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.Cuenta;
import com.grupo06.cajaahorro.model.EstadoCuenta;
import com.grupo06.cajaahorro.model.EstadoSocio;
import com.grupo06.cajaahorro.model.Socio;
import com.grupo06.cajaahorro.model.TipoCuenta;
import com.grupo06.cajaahorro.repository.CuentaRepository;

@ExtendWith(MockitoExtension.class)
class CuentaServiceTest {

    @Mock
    private CuentaRepository repositorio;

    @Mock
    private SocioService socioService;

    @InjectMocks
    private CuentaService servicio;

    private static Socio socio(EstadoSocio estado) {
        Socio s = new Socio();
        s.setIdSocio(1);
        s.setEstado(estado);
        return s;
    }

    private static Cuenta cuenta(EstadoCuenta estado, String saldo, String pignorado) {
        Cuenta c = new Cuenta();
        c.setIdCuenta(10);
        c.setSocio(socio(EstadoSocio.ACTIVO));
        c.setNumeroCuenta("AHO-2026-000001");
        c.setTipoCuenta(TipoCuenta.AHORRO_VISTA);
        c.setEstado(estado);
        c.setSaldo(new BigDecimal(saldo));
        c.setSaldoPignorado(new BigDecimal(pignorado));
        return c;
    }

    @ParameterizedTest
    @EnumSource(TipoCuenta.class)
    void abreLaCuentaEnCeroConElPrefijoDelTipo(TipoCuenta tipo) {
        when(socioService.obtener(1)).thenReturn(socio(EstadoSocio.ACTIVO));
        when(repositorio.save(any(Cuenta.class))).thenAnswer(i -> i.getArgument(0));
        String prefijo = tipo == TipoCuenta.AHORRO_VISTA ? "AHO" : "APO";

        CuentaResponse r = servicio.abrir(new AperturaCuentaRequest(1, tipo));

        assertThat(r.numeroCuenta()).matches(prefijo + "-" + LocalDate.now().getYear() + "-\\d{6}");
        assertThat(r.saldo()).isEqualTo(new BigDecimal("0.00"));
        assertThat(r.saldoPignorado()).isEqualTo(new BigDecimal("0.00"));
        assertThat(r.estado()).isEqualTo(EstadoCuenta.ACTIVA);
        assertThat(r.fechaApertura()).isEqualTo(LocalDate.now());
        assertThat(r.idSocio()).isEqualTo(1);
    }

    @Test
    void generaOtroNumeroSiElPrimeroYaExiste() {
        when(socioService.obtener(1)).thenReturn(socio(EstadoSocio.ACTIVO));
        when(repositorio.existsByNumeroCuenta(anyString())).thenReturn(true, false);
        when(repositorio.save(any(Cuenta.class))).thenAnswer(i -> i.getArgument(0));

        servicio.abrir(new AperturaCuentaRequest(1, TipoCuenta.APORTACION));

        verify(repositorio, times(2)).existsByNumeroCuenta(anyString());
    }

    @Test
    void noAbreCuentasASociosInactivos() {
        when(socioService.obtener(1)).thenReturn(socio(EstadoSocio.INACTIVO));

        assertThatThrownBy(() -> servicio.abrir(new AperturaCuentaRequest(1, TipoCuenta.AHORRO_VISTA)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("socios activos");
        verify(repositorio, never()).save(any());
    }

    @ParameterizedTest
    @EnumSource(value = EstadoCuenta.class, names = { "BLOQUEADA", "CERRADA" })
    void bloqueaOCierraUnaCuentaSinSaldo(EstadoCuenta nuevo) {
        Cuenta c = cuenta(EstadoCuenta.ACTIVA, "0.00", "0.00");
        when(repositorio.findForUpdateByIdCuenta(10)).thenReturn(Optional.of(c));

        assertThat(servicio.cambiarEstado(10, new CambioEstadoCuentaRequest(nuevo)).estado()).isEqualTo(nuevo);
        assertThat(c.getEstado()).isEqualTo(nuevo);
    }

    @Test
    void noCierraUnaCuentaConUnCentavoDeSaldo() {
        Cuenta c = cuenta(EstadoCuenta.ACTIVA, "0.01", "0.00");
        when(repositorio.findForUpdateByIdCuenta(10)).thenReturn(Optional.of(c));

        assertThatThrownBy(() -> servicio.cambiarEstado(10, new CambioEstadoCuentaRequest(EstadoCuenta.CERRADA)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("saldo USD 0.00");
        assertThat(c.getEstado()).isEqualTo(EstadoCuenta.ACTIVA);
    }

    @Test
    void noBloqueaUnaCuentaQueRespaldaCreditos() {
        Cuenta c = cuenta(EstadoCuenta.ACTIVA, "0.00", "50.00");
        when(repositorio.findForUpdateByIdCuenta(10)).thenReturn(Optional.of(c));

        assertThatThrownBy(() -> servicio.cambiarEstado(10, new CambioEstadoCuentaRequest(EstadoCuenta.BLOQUEADA)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("pignorado");
        assertThat(c.getEstado()).isEqualTo(EstadoCuenta.ACTIVA);
    }

    @Test
    void reactivaUnaCuentaBloqueadaAunqueTengaSaldo() {
        when(repositorio.findForUpdateByIdCuenta(10))
                .thenReturn(Optional.of(cuenta(EstadoCuenta.BLOQUEADA, "25.00", "0.00")));

        CuentaResponse r = servicio.cambiarEstado(10, new CambioEstadoCuentaRequest(EstadoCuenta.ACTIVA));

        assertThat(r.estado()).isEqualTo(EstadoCuenta.ACTIVA);
    }

    @Test
    void unaCuentaCerradaNoSeReabre() {
        when(repositorio.findForUpdateByIdCuenta(10))
                .thenReturn(Optional.of(cuenta(EstadoCuenta.CERRADA, "0.00", "0.00")));

        assertThatThrownBy(() -> servicio.cambiarEstado(10, new CambioEstadoCuentaRequest(EstadoCuenta.ACTIVA)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("cerrada");
    }

    @Test
    void consultaPorIdYPorNumero() {
        Cuenta c = cuenta(EstadoCuenta.ACTIVA, "5.00", "0.00");
        when(repositorio.findById(10)).thenReturn(Optional.of(c));
        when(repositorio.findByNumeroCuenta("AHO-2026-000001")).thenReturn(Optional.of(c));

        assertThat(servicio.buscarPorId(10).saldo()).isEqualByComparingTo("5.00");
        assertThat(servicio.buscarPorNumero("AHO-2026-000001").idCuenta()).isEqualTo(10);
    }

    @Test
    void informaCuandoLaCuentaNoExiste() {
        when(repositorio.findById(99)).thenReturn(Optional.empty());
        when(repositorio.findForUpdateByIdCuenta(99)).thenReturn(Optional.empty());
        when(repositorio.findByNumeroCuenta("X")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.buscarPorId(99)).isInstanceOf(RecursoNoEncontradoException.class);
        assertThatThrownBy(() -> servicio.buscarPorNumero("X")).isInstanceOf(RecursoNoEncontradoException.class);
        assertThatThrownBy(() -> servicio.cambiarEstado(99, new CambioEstadoCuentaRequest(EstadoCuenta.CERRADA)))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void listaLasCuentasDeUnSocioExistente() {
        when(repositorio.findBySocioIdSocioOrderByIdCuentaAsc(1))
                .thenReturn(List.of(cuenta(EstadoCuenta.ACTIVA, "0.00", "0.00")));

        assertThat(servicio.listarPorSocio(1)).extracting(CuentaResponse::idCuenta).containsExactly(10);
        verify(socioService).obtener(1);
    }

    @Test
    void noListaCuentasDeUnSocioInexistente() {
        when(socioService.obtener(99)).thenThrow(new RecursoNoEncontradoException("No existe"));

        assertThatThrownBy(() -> servicio.listarPorSocio(99)).isInstanceOf(RecursoNoEncontradoException.class);
        verifyNoInteractions(repositorio);
    }
}
