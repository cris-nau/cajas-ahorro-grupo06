package com.grupo06.cajaahorro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.grupo06.cajaahorro.dto.CambioEstadoSocioRequest;
import com.grupo06.cajaahorro.dto.SocioRequest;
import com.grupo06.cajaahorro.dto.SocioResponse;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.EstadoSocio;
import com.grupo06.cajaahorro.model.Socio;
import com.grupo06.cajaahorro.repository.SocioRepository;

@ExtendWith(MockitoExtension.class)
class SocioServiceTest {

    private static final String CEDULA = "1710034065";
    private static final LocalDate ADULTO = LocalDate.now().minusYears(30);
    private static final LocalDate MENOR = LocalDate.now().minusYears(10);

    @Mock
    private SocioRepository repositorio;

    @InjectMocks
    private SocioService servicio;

    private static SocioRequest solicitud(String cedula, LocalDate nacimiento, Integer idRepresentante) {
        return new SocioRequest(cedula, "  Ana María ", " Pérez Loja ", nacimiento, " Calle Larga ",
                "0991234567", " Ana.Perez@Correo.COM ", idRepresentante);
    }

    private static Socio socio(Integer id, LocalDate nacimiento, EstadoSocio estado) {
        Socio s = new Socio();
        s.setIdSocio(id);
        s.setCedula(CEDULA);
        s.setFechaNacimiento(nacimiento);
        s.setEstado(estado);
        return s;
    }

    private void guardarDevuelveElMismoSocio() {
        when(repositorio.save(any(Socio.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void registraUnSocioActivoConLosDatosNormalizados() {
        guardarDevuelveElMismoSocio();

        SocioResponse r = servicio.crear(solicitud(CEDULA, ADULTO, null));

        assertThat(r.nombres()).isEqualTo("Ana María");
        assertThat(r.apellidos()).isEqualTo("Pérez Loja");
        assertThat(r.direccion()).isEqualTo("Calle Larga");
        assertThat(r.correo()).isEqualTo("ana.perez@correo.com");
        assertThat(r.estado()).isEqualTo(EstadoSocio.ACTIVO);
        assertThat(r.fechaRegistro()).isNotNull();
        assertThat(r.idRepresentante()).isNull();
    }

    @Test
    void rechazaUnaCedulaDuplicadaSinGuardar() {
        when(repositorio.existsByCedula(CEDULA)).thenReturn(true);

        assertThatThrownBy(() -> servicio.crear(solicitud(CEDULA, ADULTO, null)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("cédula")
                .extracting("campo").isEqualTo("cedula");
        verify(repositorio, never()).save(any());
    }

    @Test
    void exigeRepresentanteAlMenorDeEdad() {
        assertThatThrownBy(() -> servicio.crear(solicitud(CEDULA, MENOR, null)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("representante legal");
        verify(repositorio, never()).save(any());
    }

    @Test
    void quienCumpleDieciochoHoyNoNecesitaRepresentante() {
        guardarDevuelveElMismoSocio();

        SocioResponse r = servicio.crear(solicitud(CEDULA, LocalDate.now().minusYears(18), null));

        assertThat(r.idRepresentante()).isNull();
    }

    @Test
    void registraAlMenorConUnRepresentanteActivoYAdulto() {
        guardarDevuelveElMismoSocio();
        when(repositorio.findById(7)).thenReturn(Optional.of(socio(7, ADULTO, EstadoSocio.ACTIVO)));

        SocioResponse r = servicio.crear(solicitud(CEDULA, MENOR, 7));

        assertThat(r.idRepresentante()).isEqualTo(7);
    }

    @Test
    void noPermiteRepresentanteAUnAdulto() {
        assertThatThrownBy(() -> servicio.crear(solicitud(CEDULA, ADULTO, 7)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("menores de edad");
    }

    @Test
    void rechazaUnRepresentanteInactivo() {
        when(repositorio.findById(7)).thenReturn(Optional.of(socio(7, ADULTO, EstadoSocio.INACTIVO)));

        assertThatThrownBy(() -> servicio.crear(solicitud(CEDULA, MENOR, 7)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("activo y mayor de edad");
    }

    @Test
    void rechazaUnRepresentanteMenorDeEdad() {
        when(repositorio.findById(7)).thenReturn(Optional.of(socio(7, MENOR, EstadoSocio.ACTIVO)));

        assertThatThrownBy(() -> servicio.crear(solicitud(CEDULA, MENOR, 7)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("activo y mayor de edad");
    }

    @Test
    void unSocioNoPuedeSerSuPropioRepresentante() {
        when(repositorio.findById(5)).thenReturn(Optional.of(socio(5, MENOR, EstadoSocio.ACTIVO)));

        assertThatThrownBy(() -> servicio.actualizar(5, solicitud(CEDULA, MENOR, 5)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("propio representante");
    }

    @Test
    void listaTodosCuandoElFiltroEstaVacio() {
        when(repositorio.findAll()).thenReturn(List.of(socio(1, ADULTO, EstadoSocio.ACTIVO)));

        assertThat(servicio.listar("   ")).extracting(SocioResponse::idSocio).containsExactly(1);
        assertThat(servicio.listar(null)).hasSize(1);
        verify(repositorio, never()).findByApellidosContainingIgnoreCaseOrderByApellidosAsc(any());
    }

    @Test
    void filtraPorApellidosSinEspaciosSobrantes() {
        when(repositorio.findByApellidosContainingIgnoreCaseOrderByApellidosAsc("Loja"))
                .thenReturn(List.of(socio(2, ADULTO, EstadoSocio.ACTIVO)));

        assertThat(servicio.listar("  Loja ")).extracting(SocioResponse::idSocio).containsExactly(2);
    }

    @Test
    void buscaPorIdYPorCedula() {
        Socio existente = socio(3, ADULTO, EstadoSocio.ACTIVO);
        when(repositorio.findById(3)).thenReturn(Optional.of(existente));
        when(repositorio.findByCedula(CEDULA)).thenReturn(Optional.of(existente));

        assertThat(servicio.buscarPorId(3).cedula()).isEqualTo(CEDULA);
        assertThat(servicio.buscarPorCedula(CEDULA).idSocio()).isEqualTo(3);
    }

    @Test
    void informaCuandoElSocioNoExiste() {
        when(repositorio.findById(99)).thenReturn(Optional.empty());
        when(repositorio.findByCedula("0000000000")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.buscarPorId(99))
                .isInstanceOf(RecursoNoEncontradoException.class).hasMessageContaining("99");
        assertThatThrownBy(() -> servicio.buscarPorCedula("0000000000"))
                .isInstanceOf(RecursoNoEncontradoException.class).hasMessageContaining("0000000000");
    }

    @Test
    void actualizaSinConsultarDuplicadosSiLaCedulaNoCambia() {
        Socio existente = socio(3, ADULTO, EstadoSocio.ACTIVO);
        when(repositorio.findById(3)).thenReturn(Optional.of(existente));

        servicio.actualizar(3, solicitud(CEDULA, ADULTO, null));

        assertThat(existente.getNombres()).isEqualTo("Ana María");
        assertThat(existente.getTelefono()).isEqualTo("0991234567");
        verify(repositorio, never()).existsByCedula(any());
    }

    @Test
    void noPermiteCambiarALaCedulaDeOtroSocio() {
        Socio existente = socio(3, ADULTO, EstadoSocio.ACTIVO);
        when(repositorio.findById(3)).thenReturn(Optional.of(existente));
        when(repositorio.existsByCedula("0102030400")).thenReturn(true);

        assertThatThrownBy(() -> servicio.actualizar(3, solicitud("0102030400", ADULTO, null)))
                .isInstanceOf(ReglaNegocioException.class);
        assertThat(existente.getCedula()).isEqualTo(CEDULA);
    }

    @Test
    void cambiaElEstadoSinBorrarAlSocio() {
        Socio existente = socio(3, ADULTO, EstadoSocio.ACTIVO);
        when(repositorio.findById(3)).thenReturn(Optional.of(existente));

        SocioResponse r = servicio.cambiarEstado(3, new CambioEstadoSocioRequest(EstadoSocio.INACTIVO));

        assertThat(r.estado()).isEqualTo(EstadoSocio.INACTIVO);
        assertThat(existente.getEstado()).isEqualTo(EstadoSocio.INACTIVO);
        verify(repositorio, never()).delete(any());
    }
}
