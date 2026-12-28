package com.grupo06.cajaahorro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.grupo06.cajaahorro.dto.ParametroRequest;
import com.grupo06.cajaahorro.dto.ParametroResponse;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.CodigoParametro;
import com.grupo06.cajaahorro.model.Parametro;
import com.grupo06.cajaahorro.repository.ParametroRepository;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;

/**
 * RF-004 y AD-05: cada cambio es una versión nueva con fecha de vigencia. El repositorio se simula
 * con una lista en memoria para comprobar qué versión rige en cada fecha.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ParametroServiceTest {

    private static final LocalDate HOY = LocalDate.now();

    @Mock
    ParametroRepository repo;
    @Mock
    BitacoraService bitacora;
    @Mock
    UsuarioActual usuarioActual;

    ParametroService servicio;
    final List<Parametro> tabla = new ArrayList<>();

    @BeforeEach
    void preparar() {
        servicio = new ParametroService(repo, bitacora, usuarioActual);
        when(usuarioActual.id()).thenReturn(1);
        when(repo.save(any())).thenAnswer(i -> {
            Parametro p = i.getArgument(0);
            if (p.getIdParametro() == null) {
                p.setIdParametro(tabla.size() + 1);
                tabla.add(p);
            }
            return p;
        });
        when(repo.findFirstByCodigoAndFechaVigenciaLessThanEqualOrderByFechaVigenciaDesc(anyString(), any()))
                .thenAnswer(i -> tabla.stream()
                        .filter(p -> p.getCodigo().equals(i.getArgument(0)))
                        .filter(p -> !p.getFechaVigencia().isAfter(i.getArgument(1)))
                        .max(Comparator.comparing(Parametro::getFechaVigencia)));
        when(repo.findByCodigoAndFechaVigencia(anyString(), any()))
                .thenAnswer(i -> tabla.stream()
                        .filter(p -> p.getCodigo().equals(i.getArgument(0)))
                        .filter(p -> p.getFechaVigencia().equals(i.getArgument(1)))
                        .findFirst());
        when(repo.findFirstByCodigoAndFechaVigenciaAfterOrderByFechaVigenciaAsc(anyString(), any()))
                .thenReturn(Optional.empty());
    }

    @Test
    void sinFechaElCambioRigeDesdeHoyYQuedaEnBitacoraConValorAnteriorYNuevo() {
        existente(CodigoParametro.TASA_ACTIVA, "12.0000", HOY.minusMonths(2));

        ParametroResponse r = servicio.registrar(req(CodigoParametro.TASA_ACTIVA, "15", null));

        assertThat(r.fechaVigencia()).isEqualTo(HOY);
        assertThat(r.idUsuario()).isEqualTo(1);
        ArgumentCaptor<Object> previo = ArgumentCaptor.forClass(Object.class);
        ArgumentCaptor<Object> nuevo = ArgumentCaptor.forClass(Object.class);
        verify(bitacora).registrar(eq("CONFIGURACION"), eq("CAMBIAR_PARAMETRO"), eq("Parametro"), any(),
                previo.capture(), nuevo.capture());
        assertThat(((ParametroResponse) previo.getValue()).valor()).isEqualByComparingTo("12");
        assertThat(((ParametroResponse) nuevo.getValue()).valor()).isEqualByComparingTo("15");
    }

    /** Criterio de RF-004: los nuevos créditos toman la tasa nueva; los previos mantienen la original. */
    @Test
    void cadaFechaUsaLaVersionQueRegiaEseDia() {
        existente(CodigoParametro.TASA_ACTIVA, "12.0000", HOY.minusMonths(2));
        servicio.registrar(req(CodigoParametro.TASA_ACTIVA, "15", HOY.plusDays(1)));

        assertThat(servicio.valorVigente(CodigoParametro.TASA_ACTIVA, HOY.minusDays(10))).isEqualByComparingTo("12");
        assertThat(servicio.valorVigente(CodigoParametro.TASA_ACTIVA, HOY)).isEqualByComparingTo("12");
        assertThat(servicio.valorVigente(CodigoParametro.TASA_ACTIVA, HOY.plusDays(1))).isEqualByComparingTo("15");
        assertThat(tabla).hasSize(2); // la versión anterior no se modificó
        assertThat(tabla.get(0).getValor()).isEqualByComparingTo("12");
    }

    @Test
    void noSeAceptanCambiosRetroactivos() {
        assertThatThrownBy(() -> servicio.registrar(req(CodigoParametro.TASA_MORA, "2", HOY.minusDays(1))))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("retroactivos");
    }

    @Test
    void noSeRegistraDosVecesDesdeHoy() {
        existente(CodigoParametro.LIMITE_DIARIO_RETIRO, "500", HOY);
        assertThatThrownBy(() -> servicio.registrar(req(CodigoParametro.LIMITE_DIARIO_RETIRO, "800", HOY)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("desde mañana");
    }

    @Test
    void unCambioProgramadoSePuedeCorregirAntesDeQueRija() {
        Parametro programado = existente(CodigoParametro.LIMITE_DIARIO_RETIRO, "800", HOY.plusDays(5));

        servicio.registrar(req(CodigoParametro.LIMITE_DIARIO_RETIRO, "900", HOY.plusDays(5)));

        assertThat(tabla).hasSize(1);
        assertThat(programado.getValor()).isEqualByComparingTo("900");
        verify(bitacora).registrar(eq("CONFIGURACION"), eq("CORREGIR_CAMBIO_PROGRAMADO"), anyString(), any(), any(), any());
    }

    @Test
    void rechazaUnValorIgualAlVigente() {
        existente(CodigoParametro.TASA_PASIVA, "4.5", HOY.minusDays(30));
        assertThatThrownBy(() -> servicio.registrar(req(CodigoParametro.TASA_PASIVA, "4.50", HOY.plusDays(1))))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("igual");
    }

    @Test
    void validaElRangoSegunLaUnidad() {
        assertThatThrownBy(() -> servicio.registrar(req(CodigoParametro.TASA_ACTIVA, "120", null)))
                .hasMessageContaining("100 %");
        assertThatThrownBy(() -> servicio.registrar(req(CodigoParametro.PLAZO_MAXIMO_CREDITO, "12.5", null)))
                .hasMessageContaining("entero");
        assertThatThrownBy(() -> servicio.registrar(req(CodigoParametro.MONTO_MAXIMO_CREDITO, "1000.555", null)))
                .hasMessageContaining("2 decimales");
        assertThatThrownBy(() -> servicio.registrar(req(CodigoParametro.LIMITE_DIARIO_RETIRO, "0", null)))
                .hasMessageContaining("mayor que cero");
        assertThatThrownBy(() -> servicio.registrar(req(CodigoParametro.TASA_MORA, "-1", null)))
                .hasMessageContaining("negativo");
    }

    @Test
    void unParametroSinConfigurarNoTieneValorPorDefecto() {
        assertThatThrownBy(() -> servicio.valorVigente(CodigoParametro.MONTO_MAXIMO_CREDITO, HOY))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("no está configurado");
    }

    @Test
    void listarVigentesIncluyeTodosLosCodigos() {
        existente(CodigoParametro.TASA_ACTIVA, "12", HOY.minusDays(1));
        assertThat(servicio.listarVigentes(null)).hasSize(CodigoParametro.values().length)
                .anySatisfy(p -> {
                    assertThat(p.codigo()).isEqualTo(CodigoParametro.TASA_ACTIVA);
                    assertThat(p.valor()).isEqualByComparingTo("12");
                });
    }

    private ParametroRequest req(CodigoParametro codigo, String valor, LocalDate desde) {
        return new ParametroRequest(codigo, new BigDecimal(valor), desde);
    }

    private Parametro existente(CodigoParametro codigo, String valor, LocalDate desde) {
        Parametro p = new Parametro();
        p.setIdParametro(tabla.size() + 1);
        p.setCodigo(codigo.name());
        p.setNombre(codigo.getNombre());
        p.setValor(new BigDecimal(valor));
        p.setFechaVigencia(desde);
        p.setIdUsuario(1);
        tabla.add(p);
        return p;
    }

    // ---------- Consulta de un parámetro ----------

    @Test
    void vigenteDevuelveElValorQueRigeEnLaFecha() {
        existente(CodigoParametro.TASA_ACTIVA, "12.0000", HOY.minusMonths(2));
        existente(CodigoParametro.TASA_ACTIVA, "13.5000", HOY.minusDays(1));

        assertThat(servicio.vigente(CodigoParametro.TASA_ACTIVA, null).valor()).isEqualByComparingTo("13.5");
        assertThat(servicio.vigente(CodigoParametro.TASA_ACTIVA, HOY.minusMonths(1)).valor()).isEqualByComparingTo("12");
    }

    @Test
    void vigenteSinValorConfiguradoResponde404() {
        existente(CodigoParametro.TASA_ACTIVA, "12.0000", HOY.plusDays(10));

        assertThatThrownBy(() -> servicio.vigente(CodigoParametro.TASA_ACTIVA, HOY))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessage("El parámetro TASA_ACTIVA no tiene un valor vigente al " + HOY);
    }

    @Test
    void elHistorialConservaElOrdenDeLaMasRecienteALaMasAntigua() {
        Parametro nuevo = existente(CodigoParametro.TASA_ACTIVA, "13.5000", HOY);
        Parametro viejo = existente(CodigoParametro.TASA_ACTIVA, "12.0000", HOY.minusMonths(2));
        when(repo.findByCodigoOrderByFechaVigenciaDesc("TASA_ACTIVA")).thenReturn(List.of(nuevo, viejo));

        assertThat(servicio.historial(CodigoParametro.TASA_ACTIVA)).extracting(ParametroResponse::fechaVigencia)
                .containsExactly(HOY, HOY.minusMonths(2));
    }
}
