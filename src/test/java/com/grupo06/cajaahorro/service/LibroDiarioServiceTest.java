package com.grupo06.cajaahorro.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.grupo06.cajaahorro.dto.FiltroLibroDiario;
import com.grupo06.cajaahorro.dto.FiltroLibroDiario.Formato;
import com.grupo06.cajaahorro.dto.FiltroLibroDiario.Tipo;
import com.grupo06.cajaahorro.dto.LibroDiarioResponse.Linea;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.repository.LibroDiarioRepository;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class LibroDiarioServiceTest {
    private static final LocalDate DIA = LocalDate.of(2026, 12, 13);
    private final LibroDiarioRepository repositorio = mock(LibroDiarioRepository.class);
    private final AccesoFinanciero acceso = mock(AccesoFinanciero.class);
    private final LibroDiarioService servicio = new LibroDiarioService(repositorio, acceso);

    @Test
    void sumaSoloLasLineasFiltradasSinRedondearNiExigirCuadreDelFiltro() {
        var filtro = new FiltroLibroDiario(DIA, DIA, 2, Tipo.DEPOSITO, Formato.JSON);
        when(repositorio.consultar(filtro)).thenReturn(List.of(linea("0.10"), linea("0.20")));

        var diario = servicio.consultar(filtro);

        assertThat(diario.lineas()).hasSize(2);
        assertThat(diario.totalDebe()).isEqualTo(new BigDecimal("0.30"));
        assertThat(diario.totalHaber()).isEqualTo(new BigDecimal("0.00"));
        verify(acceso).exigir(AccionFinanciera.CONSULTAR_DIARIO);
        verify(acceso, never()).exigir(AccionFinanciera.EXPORTAR_DIARIO);
    }

    @Test
    void devuelveTotalesEnCeroCuandoNoHayDatos() {
        var diario = servicio.consultar(new FiltroLibroDiario(DIA, DIA, null, null, Formato.JSON));
        assertThat(diario.lineas()).isEmpty();
        assertThat(diario.totalDebe()).isEqualTo(new BigDecimal("0.00"));
        assertThat(diario.totalHaber()).isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    void rechazaRangoInvertidoAntesDeConsultar() {
        var filtro = new FiltroLibroDiario(DIA, DIA.minusDays(1), null, null, Formato.JSON);
        assertThatThrownBy(() -> servicio.consultar(filtro)).isInstanceOf(ReglaNegocioException.class);
        verifyNoInteractions(repositorio);
    }

    @Test
    void exigePermisoDeExportarAntesDeAccederALosDatos() {
        when(acceso.exigir(AccionFinanciera.EXPORTAR_DIARIO)).thenThrow(new SecurityException());
        for (var formato : List.of(Formato.PDF, Formato.XLSX)) {
            var filtro = new FiltroLibroDiario(DIA, DIA, null, null, formato);
            assertThatThrownBy(() -> servicio.consultar(filtro)).isInstanceOf(SecurityException.class);
        }
        verifyNoInteractions(repositorio);
    }

    private Linea linea(String debe) {
        return new Linea(1L, DIA.atStartOfDay(), "DEPOSITO", "Ahorro", "01", "Caja",
                new BigDecimal(debe), new BigDecimal("0.00"));
    }
}
