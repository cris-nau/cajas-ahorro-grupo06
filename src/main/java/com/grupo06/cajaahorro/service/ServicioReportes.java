package com.grupo06.cajaahorro.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.grupo06.cajaahorro.dto.CarteraCreditosResponse;
import com.grupo06.cajaahorro.dto.FormatoReporte;
import com.grupo06.cajaahorro.dto.HistorialAhorrosResponse;
import com.grupo06.cajaahorro.dto.ResumenAportacionesResponse;
import com.grupo06.cajaahorro.exception.AccesoFinancieroException;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.Accion;
import com.grupo06.cajaahorro.model.CodigoParametro;
import com.grupo06.cajaahorro.model.EstadoCredito;
import com.grupo06.cajaahorro.model.Modulo;
import com.grupo06.cajaahorro.model.TipoCuenta;
import com.grupo06.cajaahorro.repository.ReporteRepository;
import com.grupo06.cajaahorro.repository.ReporteRepository.CuentaReporte;
import com.grupo06.cajaahorro.repository.ReporteRepository.FilaCartera;

/** Módulo 6: Historial de Ahorros, Resumen de Aportaciones (RF-021) y Cartera de Créditos (RF-022). */
@Service
public class ServicioReportes {

    private static final BigDecimal CERO = BigDecimal.ZERO.setScale(2);

    private final ReporteRepository reportes;
    private final ParametroService parametros;
    private final UsuarioActual usuarioActual;

    public ServicioReportes(ReporteRepository reportes, ParametroService parametros, UsuarioActual usuarioActual) {
        this.reportes = reportes;
        this.parametros = parametros;
        this.usuarioActual = usuarioActual;
    }

    /** Las descargas PDF y XLSX exigen REPORTES:EXPORTAR; la consulta JSON, REPORTES:CONSULTAR (filtro). */
    public void exigirFormato(FormatoReporte formato) {
        if (formato != FormatoReporte.JSON && !usuarioActual.tienePermiso(Modulo.REPORTES.permiso(Accion.EXPORTAR))) {
            throw new AccesoFinancieroException(HttpStatus.FORBIDDEN, "No tiene permiso para exportar reportes");
        }
    }

    // ---------------------------------------------------------------- RF-021 (a)

    @Transactional(readOnly = true)
    public HistorialAhorrosResponse historialAhorros(String numeroCuenta, String cedula, LocalDate desde,
                                                     LocalDate hasta) {
        LocalDate corte = validarRango(desde, hasta);
        List<CuentaReporte> lista = cuentas(TipoCuenta.AHORRO_VISTA, numeroCuenta, cedula);
        LocalDateTime inicio = desde.atStartOfDay();
        LocalDateTime fin = corte.plusDays(1).atStartOfDay();
        List<HistorialAhorrosResponse.CuentaHistorial> resultado = new ArrayList<>();
        for (CuentaReporte c : lista) {
            BigDecimal inicial = reportes.saldoAntesDe(c.idCuenta(), inicio).orElse(CERO);
            var movimientos = reportes.movimientos(c.idCuenta(), inicio, fin);
            BigDecimal ingresos = suma(movimientos.stream().filter(m -> "DEPOSITO".equals(m.tipo()))
                    .map(ReporteRepository.FilaMovimiento::monto).toList());
            BigDecimal egresos = suma(movimientos.stream().filter(m -> "RETIRO".equals(m.tipo()))
                    .map(ReporteRepository.FilaMovimiento::monto).toList());
            BigDecimal saldoCorte = inicial.add(ingresos).subtract(egresos);
            boolean incluyeHoy = corte.equals(LocalDate.now());
            resultado.add(new HistorialAhorrosResponse.CuentaHistorial(c.numeroCuenta(), c.cedula(), c.socio(),
                    inicial, ingresos, egresos, saldoCorte,
                    incluyeHoy ? c.saldoActual() : null,
                    incluyeHoy ? saldoCorte.compareTo(c.saldoActual()) == 0 : null,
                    movimientos.stream().map(m -> new HistorialAhorrosResponse.Linea(m.fechaHora(), m.comprobante(),
                            m.tipo(), m.monto(), m.saldoPosterior(), m.concepto())).toList()));
        }
        return new HistorialAhorrosResponse(desde, hasta, corte, resultado);
    }

    public static TablaExportable tabla(HistorialAhorrosResponse r) {
        List<List<?>> filas = new ArrayList<>();
        for (var c : r.cuentas()) {
            filas.add(List.of(c.numeroCuenta(), c.socio(), "", "SALDO INICIAL", "", c.saldoInicial()));
            c.movimientos().forEach(m -> filas.add(List.of(c.numeroCuenta(), m.fechaHora().toString(), m.comprobante(),
                    m.tipo(), m.monto(), m.saldoPosterior())));
            filas.add(List.of(c.numeroCuenta(), "Ingresos " + c.totalIngresos() + " · Egresos " + c.totalEgresos(),
                    "", "SALDO AL CORTE", "", c.saldoCorte()));
        }
        return new TablaExportable("Historial de Ahorros", periodo(r.desde(), r.hasta(), r.fechaCorte()),
                List.of("Cuenta", "Fecha / Socio", "Comprobante", "Tipo", "Monto USD", "Saldo USD"),
                new int[]{16, 26, 12, 16, 15, 15}, filas);
    }

    // ---------------------------------------------------------------- RF-021 (b)

    @Transactional(readOnly = true)
    public ResumenAportacionesResponse resumenAportaciones(String numeroCuenta, String cedula, Integer idTipo,
                                                           LocalDate desde, LocalDate hasta) {
        LocalDate corte = validarRango(desde, hasta);
        List<CuentaReporte> lista = cuentas(TipoCuenta.APORTACION, numeroCuenta, cedula);
        LocalDateTime inicio = desde.atStartOfDay();
        LocalDateTime fin = corte.plusDays(1).atStartOfDay();
        boolean incluyeHoy = corte.equals(LocalDate.now());
        List<ResumenAportacionesResponse.CuentaAportaciones> resultado = new ArrayList<>();
        for (CuentaReporte c : lista) {
            var tipos = reportes.aportaciones(c.idCuenta(), inicio, fin, idTipo).stream()
                    .map(f -> new ResumenAportacionesResponse.PorTipo(f.idTipoAportacion(), f.tipo(), f.saldoInicial(),
                            f.aportado(), f.retirado(), f.saldoInicial().add(f.aportado()).subtract(f.retirado())))
                    .toList();
            BigDecimal inicial = suma(tipos, ResumenAportacionesResponse.PorTipo::saldoInicial);
            BigDecimal aportado = suma(tipos, ResumenAportacionesResponse.PorTipo::aportado);
            BigDecimal retirado = suma(tipos, ResumenAportacionesResponse.PorTipo::retirado);
            BigDecimal neto = inicial.add(aportado).subtract(retirado);
            boolean comparar = incluyeHoy && idTipo == null;
            resultado.add(new ResumenAportacionesResponse.CuentaAportaciones(c.numeroCuenta(), c.cedula(), c.socio(),
                    tipos, inicial, aportado, retirado, neto, comparar ? c.saldoActual() : null,
                    comparar ? neto.compareTo(c.saldoActual()) == 0 : null));
        }
        return new ResumenAportacionesResponse(desde, hasta, corte, resultado);
    }

    public static TablaExportable tabla(ResumenAportacionesResponse r) {
        List<List<?>> filas = new ArrayList<>();
        for (var c : r.cuentas()) {
            c.tipos().forEach(t -> filas.add(List.of(c.numeroCuenta(), c.socio(), t.tipo(), t.saldoInicial(),
                    t.aportado(), t.retirado(), t.saldoNeto())));
            filas.add(List.of(c.numeroCuenta(), c.socio(), "TOTAL", c.saldoInicial(), c.aportado(), c.retirado(),
                    c.saldoNeto()));
        }
        return new TablaExportable("Resumen de Aportaciones", periodo(r.desde(), r.hasta(), r.fechaCorte()),
                List.of("Cuenta", "Socio", "Tipo", "Saldo inicial", "Aportado", "Retirado", "Saldo neto"),
                new int[]{14, 20, 18, 12, 12, 12, 12}, filas);
    }

    // ---------------------------------------------------------------- RF-022

    @Transactional(readOnly = true)
    public CarteraCreditosResponse carteraCreditos(LocalDate desde, LocalDate hasta, EstadoCredito estado,
                                                   String cedula) {
        LocalDate corte = validarRango(desde, hasta);
        if (estado == EstadoCredito.APROBADO) {
            throw new ReglaNegocioException("La cartera incluye créditos VIGENTE, VENCIDO o CANCELADO", "estado");
        }
        BigDecimal tasaMora;
        try {
            tasaMora = parametros.valorVigente(CodigoParametro.TASA_MORA, corte);
        } catch (ReglaNegocioException sinParametro) {
            tasaMora = null; // sin tasa configurada la mora se informa en 0.00 y tasaMora queda vacía
        }
        List<FilaCartera> filas = reportes.cartera(desde, corte, blancoANulo(cedula),
                estado == null ? null : estado.name(), tasaMora == null ? BigDecimal.ZERO : tasaMora);
        var totales = new CarteraCreditosResponse.Totales(filas.size(),
                suma(filas, FilaCartera::montoOtorgado), suma(filas, FilaCartera::capitalPendiente),
                suma(filas, FilaCartera::interesesPendientes), suma(filas, FilaCartera::totalCuotasPendientes),
                suma(filas, FilaCartera::capitalVencido), suma(filas, FilaCartera::moraDevengada));
        return new CarteraCreditosResponse(desde, hasta, corte, estado == null ? null : estado.name(), tasaMora,
                filas, totales);
    }

    public static TablaExportable tabla(CarteraCreditosResponse r) {
        List<List<?>> filas = new ArrayList<>();
        r.creditos().forEach(f -> filas.add(List.of(f.numeroCredito(), f.socio(), f.montoOtorgado(),
                f.cuotasPagadas() + "/" + (f.cuotasPagadas() + f.cuotasPendientes()), f.capitalPendiente(),
                f.interesesPendientes(), f.totalCuotasPendientes(), String.valueOf(f.diasMora()), f.moraDevengada(),
                f.estado())));
        var t = r.totales();
        filas.add(List.of("TOTAL", t.creditos() + " créditos", t.montoOtorgado(), "", t.capitalPendiente(),
                t.interesesPendientes(), t.totalCuotasPendientes(), "", t.moraDevengada(),
                "Vencida " + t.carteraVencida()));
        return new TablaExportable("Cartera de Créditos", periodo(r.desde(), r.hasta(), r.fechaCorte()),
                List.of("Crédito", "Socio", "Otorgado", "Pagadas", "Capital pend.", "Interés pend.", "Total pend.",
                        "Días mora", "Mora", "Estado"),
                new int[]{12, 16, 10, 7, 10, 10, 10, 7, 8, 10}, filas);
    }

    // ---------------------------------------------------------------- apoyo

    /** Devuelve la fecha de corte: el fin del período o hoy si el período termina en el futuro. */
    private static LocalDate validarRango(LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null) {
            throw new ReglaNegocioException("Indique las fechas desde y hasta", "desde");
        }
        if (desde.isAfter(hasta)) {
            throw new ReglaNegocioException("La fecha desde no puede ser posterior a la fecha hasta", "desde");
        }
        LocalDate hoy = LocalDate.now();
        if (desde.isAfter(hoy)) {
            throw new ReglaNegocioException("El período no puede empezar en el futuro", "desde");
        }
        return hasta.isAfter(hoy) ? hoy : hasta;
    }

    private List<CuentaReporte> cuentas(TipoCuenta tipo, String numeroCuenta, String cedula) {
        String numero = blancoANulo(numeroCuenta);
        String ced = blancoANulo(cedula);
        if (numero == null && ced == null) {
            throw new ReglaNegocioException("Indique el número de cuenta o la cédula del socio", "numeroCuenta");
        }
        List<CuentaReporte> lista = reportes.cuentas(tipo, numero, ced);
        if (lista.isEmpty()) {
            throw new RecursoNoEncontradoException("No hay cuentas de " + (tipo == TipoCuenta.AHORRO_VISTA
                    ? "ahorro" : "aportación") + " con esos datos");
        }
        return lista;
    }

    private static String periodo(LocalDate desde, LocalDate hasta, LocalDate corte) {
        return "Del " + desde + " al " + hasta + (corte.equals(hasta) ? "" : " · corte al " + corte);
    }

    private static BigDecimal suma(List<BigDecimal> valores) {
        return valores.stream().reduce(CERO, BigDecimal::add);
    }

    private static <T> BigDecimal suma(List<T> filas, Function<T, BigDecimal> campo) {
        return filas.stream().map(campo).reduce(CERO, BigDecimal::add);
    }

    private static String blancoANulo(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }
}
