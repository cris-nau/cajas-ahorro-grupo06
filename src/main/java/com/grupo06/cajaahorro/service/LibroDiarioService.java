package com.grupo06.cajaahorro.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.grupo06.cajaahorro.dto.FiltroLibroDiario;
import com.grupo06.cajaahorro.dto.FiltroLibroDiario.Formato;
import com.grupo06.cajaahorro.dto.LibroDiarioResponse;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.repository.LibroDiarioRepository;

@Service
public class LibroDiarioService {
    private final LibroDiarioRepository repositorio;
    private final AccesoFinanciero acceso;

    public LibroDiarioService(LibroDiarioRepository repositorio, AccesoFinanciero acceso) {
        this.repositorio = repositorio;
        this.acceso = acceso;
    }

    @Transactional(readOnly = true)
    public LibroDiarioResponse consultar(FiltroLibroDiario filtro) {
        acceso.exigir(AccionFinanciera.CONSULTAR_DIARIO);
        if (filtro.formato() != Formato.JSON) {
            acceso.exigir(AccionFinanciera.EXPORTAR_DIARIO);
        }
        if (filtro.desde().isAfter(filtro.hasta())) {
            throw new ReglaNegocioException("La fecha final debe ser igual o posterior a la inicial", "hasta");
        }
        var lineas = repositorio.consultar(filtro);
        BigDecimal debe = BigDecimal.ZERO.setScale(2);
        BigDecimal haber = BigDecimal.ZERO.setScale(2);
        for (var linea : lineas) {
            debe = debe.add(linea.debe());
            haber = haber.add(linea.haber());
        }
        return new LibroDiarioResponse(filtro.desde(), filtro.hasta(), lineas, debe, haber);
    }

    public static TablaExportable tabla(LibroDiarioResponse diario) {
        List<List<?>> filas = new ArrayList<>();
        for (var linea : diario.lineas()) {
            filas.add(List.of(linea.numeroAsiento().toString(), linea.fechaHora().toString().replace('T', ' '),
                    linea.tipo(), linea.glosa(), linea.codigo(), linea.nombre(), linea.debe(), linea.haber()));
        }
        filas.add(List.of("Totales", "", "", "", "", "", diario.totalDebe(), diario.totalHaber()));
        return new TablaExportable("Libro Diario", diario.desde() + " al " + diario.hasta() + "   |   USD",
                List.of("Asiento", "Fecha y hora", "Operación", "Glosa", "Código", "Cuenta", "Debe", "Haber"),
                new int[]{8, 12, 11, 21, 10, 14, 12, 12}, filas);
    }
}
