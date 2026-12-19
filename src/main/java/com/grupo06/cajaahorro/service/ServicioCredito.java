package com.grupo06.cajaahorro.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.grupo06.cajaahorro.dto.*;
import com.grupo06.cajaahorro.exception.AccesoFinancieroException;
import com.grupo06.cajaahorro.exception.RecursoNoEncontradoException;
import com.grupo06.cajaahorro.exception.ReglaNegocioException;
import com.grupo06.cajaahorro.model.*;
import com.grupo06.cajaahorro.repository.CreditoRepository;
import com.grupo06.cajaahorro.repository.CuentaRepository;
import com.grupo06.cajaahorro.repository.MovimientoRepository;
import com.grupo06.cajaahorro.repository.SocioRepository;

import org.springframework.http.HttpStatus;

/**
 * Módulo 4: Créditos (RF-013 a RF-017). Cada operación es una transacción (AD-02): el desembolso
 * y el pago crean su asiento con ServicioContable.automatico (RF-018) en la misma transacción, así
 * que si algo falla no queda ni el cambio en cartera ni el asiento. Estados según la Figura 5.
 */
@Service
public class ServicioCredito {

    private static final String PERMISO_COMITE = Modulo.CREDITOS.permiso(Accion.APROBAR);
    private static final BigDecimal CERO = BigDecimal.ZERO.setScale(2);

    private final CreditoRepository creditos;
    private final SocioRepository socios;
    private final CuentaRepository cuentas;
    private final MovimientoRepository movimientos;
    private final ParametroService parametros;
    private final ServicioContable contable;
    private final ConfiguracionCredito configuracion;
    private final BitacoraService bitacora;
    private final UsuarioActual usuarioActual;

    public ServicioCredito(CreditoRepository creditos, SocioRepository socios, CuentaRepository cuentas,
                           MovimientoRepository movimientos, ParametroService parametros,
                           ServicioContable contable, ConfiguracionCredito configuracion,
                           BitacoraService bitacora, UsuarioActual usuarioActual) {
        this.creditos = creditos;
        this.socios = socios;
        this.cuentas = cuentas;
        this.movimientos = movimientos;
        this.parametros = parametros;
        this.contable = contable;
        this.configuracion = configuracion;
        this.bitacora = bitacora;
        this.usuarioActual = usuarioActual;
    }

    // ---------------------------------------------------------------- RF-013

    /** Registra la solicitud en PENDIENTE_EVALUACION. No toca cartera ni Libro Diario. */
    @Transactional
    public SolicitudCreditoResponse registrarSolicitud(SolicitudCreditoRequest req) {
        Integer usuario = usuarioActual.id();
        LocalDate hoy = LocalDate.now();
        Socio socio = socios.findByCedula(req.cedula())
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe un socio con la cédula " + req.cedula()));
        if (socio.getEstado() != EstadoSocio.ACTIVO) {
            throw new ReglaNegocioException("Solo un socio activo puede solicitar un crédito", "cedula");
        }
        if (creditos.tieneSolicitudPendiente(socio.getIdSocio())) {
            throw new ReglaNegocioException("El socio ya tiene una solicitud pendiente de evaluación", "cedula");
        }
        if (creditos.tieneCreditoEnMora(socio.getIdSocio(), hoy)) {
            throw new ReglaNegocioException("El socio tiene un crédito con cuotas vencidas", "cedula");
        }
        validarTopes(req.monto(), req.numeroCuotas(), req.frecuencia(), hoy);

        Socio garante = null;
        if (req.cedulaGarante() != null && !req.cedulaGarante().isBlank()) {
            garante = socios.findByCedula(req.cedulaGarante())
                    .orElseThrow(() -> new ReglaNegocioException("El garante no está registrado como socio",
                            "cedulaGarante"));
            if (garante.getEstado() != EstadoSocio.ACTIVO || garante.getIdSocio().equals(socio.getIdSocio())) {
                throw new ReglaNegocioException("El garante debe ser otro socio activo", "cedulaGarante");
            }
        }
        Cuenta garantia = null;
        if (req.numeroCuentaGarantia() != null && !req.numeroCuentaGarantia().isBlank()) {
            garantia = cuentas.findByNumeroCuenta(req.numeroCuentaGarantia())
                    .orElseThrow(() -> new ReglaNegocioException("La cuenta de garantía no existe",
                            "numeroCuentaGarantia"));
            Integer titular = garantia.getSocio().getIdSocio();
            boolean propia = titular.equals(socio.getIdSocio())
                    || (garante != null && titular.equals(garante.getIdSocio()));
            if (garantia.getEstado() != EstadoCuenta.ACTIVA || !propia) {
                throw new ReglaNegocioException("La cuenta de garantía debe estar activa y ser del socio o del garante",
                        "numeroCuentaGarantia");
            }
        }

        SolicitudCredito s = new SolicitudCredito();
        Integer id = creditos.reservarIdSolicitud();
        s.setIdSolicitud(id);
        s.setNumeroSolicitud(numero("SOL", hoy, id));
        s.setSocio(socio);
        s.setIdUsuarioRegistra(usuario);
        s.setGarante(garante);
        s.setCuentaGarantia(garantia);
        s.setMontoSolicitado(req.monto().setScale(2));
        s.setNumeroCuotas(req.numeroCuotas().shortValue());
        s.setFrecuencia(req.frecuencia());
        s.setDestino(req.destino().trim());
        s.setFechaSolicitud(LocalDateTime.now().truncatedTo(ChronoUnit.MICROS));
        s.setEstado(EstadoSolicitud.PENDIENTE_EVALUACION);
        creditos.insertar(s);

        SolicitudCreditoResponse respuesta = SolicitudCreditoResponse.desde(s, null);
        bitacora.registrar("CREDITOS", "REGISTRAR_SOLICITUD", "SolicitudCredito", id, null, respuesta);
        return respuesta;
    }

    /** RF-004: monto y plazo dentro de los topes vigentes en la fecha de la solicitud. */
    private void validarTopes(BigDecimal monto, int cuotas, FrecuenciaPago frecuencia, LocalDate dia) {
        BigDecimal maximo = parametros.valorVigente(CodigoParametro.MONTO_MAXIMO_CREDITO, dia);
        if (monto.compareTo(maximo) > 0) {
            throw new ReglaNegocioException("El monto supera el máximo vigente de USD " + maximo.toPlainString(),
                    "monto");
        }
        BigDecimal plazoMaximo = parametros.valorVigente(CodigoParametro.PLAZO_MAXIMO_CREDITO, dia);
        if (BigDecimal.valueOf(frecuencia.mesesEquivalentes(cuotas)).compareTo(plazoMaximo) > 0) {
            throw new ReglaNegocioException("El plazo supera el máximo vigente de "
                    + plazoMaximo.stripTrailingZeros().toPlainString() + " meses", "numeroCuotas");
        }
    }

    @Transactional(readOnly = true)
    public List<SolicitudCreditoResponse> listarSolicitudes(EstadoSolicitud estado) {
        return creditos.solicitudes(estado).stream()
                .map(s -> SolicitudCreditoResponse.desde(s, null)).toList();
    }

    // ---------------------------------------------------------------- RF-014

    /** Información que el Comité revisa antes de resolver. */
    @Transactional(readOnly = true)
    public EvaluacionSolicitudResponse evaluar(String numeroSolicitud) {
        SolicitudCredito s = solicitud(numeroSolicitud, false);
        Integer idSocio = s.getSocio().getIdSocio();
        var lista = cuentas.findBySocioIdSocioOrderByIdCuentaAsc(idSocio).stream()
                .map(c -> new EvaluacionSolicitudResponse.CuentaSocio(c.getNumeroCuenta(), c.getTipoCuenta(),
                        c.getSaldo(), c.getSaldoPignorado(), c.getEstado())).toList();
        var historial = creditos.creditosDelSocio(idSocio).stream()
                .map(c -> new EvaluacionSolicitudResponse.CreditoPrevio(c.getNumeroCredito(), c.getMontoAprobado(),
                        c.getSaldoCapital(), c.getEstado())).toList();
        BigDecimal tasa = s.getEstado() == EstadoSolicitud.PENDIENTE_EVALUACION
                ? parametros.valorVigente(CodigoParametro.TASA_ACTIVA, LocalDate.now()) : null;
        return new EvaluacionSolicitudResponse(SolicitudCreditoResponse.desde(s, null), tasa,
                total(lista, TipoCuenta.AHORRO_VISTA), total(lista, TipoCuenta.APORTACION), lista, historial);
    }

    private static BigDecimal total(List<EvaluacionSolicitudResponse.CuentaSocio> lista, TipoCuenta tipo) {
        return lista.stream().filter(c -> c.tipo() == tipo).map(EvaluacionSolicitudResponse.CuentaSocio::saldo)
                .reduce(CERO, BigDecimal::add);
    }

    /**
     * Solo el Comité resuelve (RNF-SEG-02). Al aprobar se crea el crédito una sola vez, con la tasa
     * vigente, y se genera su tabla (RF-015). Una solicitud rechazada no genera crédito.
     */
    @Transactional
    public SolicitudCreditoResponse resolver(String numeroSolicitud, ResolucionSolicitudRequest req) {
        if (!usuarioActual.tienePermiso(PERMISO_COMITE)) {
            throw new AccesoFinancieroException(HttpStatus.FORBIDDEN, "Solo el Comité de Crédito resuelve solicitudes");
        }
        Integer usuario = usuarioActual.id();
        SolicitudCredito s = solicitud(numeroSolicitud, true);
        if (usuario.equals(s.getIdUsuarioRegistra())) {
            throw new ReglaNegocioException("Quien registró la solicitud no puede resolverla", "numeroSolicitud");
        }
        SolicitudCreditoResponse previo = SolicitudCreditoResponse.desde(s, null);
        LocalDateTime ahora = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
        if (req.decision() == EstadoSolicitud.APROBADO && req.montoAprobado() != null
                && req.montoAprobado().compareTo(s.getMontoSolicitado()) > 0) {
            throw new ReglaNegocioException("El monto aprobado no puede superar el solicitado", "montoAprobado");
        }
        s.resolver(req.decision(), usuario, req.dictamen(), ahora);

        String numeroCredito = null;
        if (s.getEstado() == EstadoSolicitud.APROBADO) {
            Credito c = crearCredito(s, req.montoAprobado() == null ? s.getMontoSolicitado()
                    : req.montoAprobado().setScale(2), ahora.toLocalDate());
            numeroCredito = c.getNumeroCredito();
        }
        creditos.sincronizar();
        SolicitudCreditoResponse nuevo = SolicitudCreditoResponse.desde(s, numeroCredito);
        bitacora.registrar("CREDITOS", s.getEstado() == EstadoSolicitud.APROBADO ? "APROBAR_SOLICITUD"
                : "RECHAZAR_SOLICITUD", "SolicitudCredito", s.getIdSolicitud(), previo, nuevo);
        return nuevo;
    }

    /** RF-015: crédito APROBADO con su tabla de amortización persistida. */
    private Credito crearCredito(SolicitudCredito s, BigDecimal monto, LocalDate fechaBase) {
        BigDecimal tasa = parametros.valorVigente(CodigoParametro.TASA_ACTIVA, fechaBase);
        Credito c = new Credito();
        Integer id = creditos.reservarIdCredito();
        c.setIdCredito(id);
        c.setNumeroCredito(numero("CRE", fechaBase, id));
        c.setSolicitud(s);
        c.setMontoAprobado(monto);
        c.setTasaInteres(tasa);
        c.setFechaBase(fechaBase);
        c.setSaldoCapital(monto);
        c.setEstado(EstadoCredito.APROBADO);
        c.asignarTabla(TablaAmortizacion.frances(monto, tasa, s.getNumeroCuotas(), s.getFrecuencia(), fechaBase));
        creditos.insertar(c);
        return c;
    }

    // ---------------------------------------------------------------- consultas

    @Transactional(readOnly = true)
    public List<CreditoResponse> listar(String cedula, EstadoCredito estado) {
        return creditos.creditos(blancoANulo(cedula), estado).stream()
                .map(c -> CreditoResponse.desde(c, false)).toList();
    }

    @Transactional(readOnly = true)
    public CreditoResponse consultar(String numeroCredito) {
        return CreditoResponse.desde(credito(numeroCredito, false), true);
    }

    /** RF-015: tabla imprimible/exportable. */
    @Transactional(readOnly = true)
    public TablaExportable tablaExportable(String numeroCredito) {
        Credito c = credito(numeroCredito, false);
        var s = c.getSolicitud();
        List<List<?>> filas = new ArrayList<>();
        c.getCuotas().forEach(q -> filas.add(List.of(q.getNumeroCuota().toString(), q.getFechaVencimiento().toString(),
                q.getCapital(), q.getInteres(), q.getTotalCuota(), q.getSaldoCapital(), q.getEstado().name())));
        return new TablaExportable("Tabla de amortización " + c.getNumeroCredito(),
                s.getSocio().getNombres() + " " + s.getSocio().getApellidos() + " · USD " + c.getMontoAprobado()
                        + " · Tasa " + c.getTasaInteres().stripTrailingZeros().toPlainString() + " % anual · "
                        + s.getFrecuencia(),
                List.of("Cuota", "Vencimiento", "Capital", "Interés", "Total", "Saldo", "Estado"),
                new int[]{8, 16, 15, 15, 15, 16, 15}, filas);
    }

    // ---------------------------------------------------------------- RF-016

    /**
     * Entrega el préstamo. Con confirmar=false solo devuelve el resumen para el modal (RNF-USA-03).
     * Con true: asiento (Debe cartera / Haber caja o depósitos a la vista), crédito VIGENTE y
     * vencimientos fijados desde hoy, todo en una transacción.
     */
    @Transactional
    public DesembolsoResponse desembolsar(String numeroCredito, DesembolsoRequest req) {
        Integer usuario = usuarioActual.id();
        Credito c = credito(numeroCredito, true);
        if (c.getEstado() != EstadoCredito.APROBADO || c.getIdAsientoDesembolso() != null) {
            throw new ReglaNegocioException("Solo se desembolsa una vez un crédito en estado APROBADO", "numeroCredito");
        }
        SolicitudCredito s = c.getSolicitud();
        Socio socio = s.getSocio();
        LocalDate hoy = LocalDate.now();
        boolean confirmar = Boolean.TRUE.equals(req.confirmar());
        Cuenta destino = null;
        if (req.modalidad() == ModalidadEntrega.ACREDITACION) {
            if (req.numeroCuentaAhorro() == null || req.numeroCuentaAhorro().isBlank()) {
                throw new ReglaNegocioException("Indique la cuenta de ahorro donde se acredita", "numeroCuentaAhorro");
            }
            // Al confirmar, la cuenta se lee ya bloqueada (FOR UPDATE) para que el saldo no quede
            // desactualizado por un depósito o retiro simultáneo (mismo bloqueo que usa Movimientos).
            destino = (confirmar ? cuentas.findForUpdateByNumeroCuenta(req.numeroCuentaAhorro())
                    : cuentas.findByNumeroCuenta(req.numeroCuentaAhorro()))
                    .orElseThrow(() -> new RecursoNoEncontradoException("Cuenta no disponible"));
            if (destino.getTipoCuenta() != TipoCuenta.AHORRO_VISTA || destino.getEstado() != EstadoCuenta.ACTIVA
                    || !destino.getSocio().getIdSocio().equals(socio.getIdSocio())) {
                throw new ReglaNegocioException("Use una cuenta de ahorro a la vista activa del mismo socio",
                        "numeroCuentaAhorro");
            }
        } else if (req.numeroCuentaAhorro() != null && !req.numeroCuentaAhorro().isBlank()) {
            throw new ReglaNegocioException("El desembolso en efectivo no lleva cuenta de ahorro", "numeroCuentaAhorro");
        }
        var cuentasContables = configuracion.cuentas();
        CuotaAmortizacion primera = c.getCuotas().get(0);
        LocalDate primerVencimiento = s.getFrecuencia().vencimiento(hoy, 1);
        String titular = socio.getNombres() + " " + socio.getApellidos();

        if (!confirmar) {
            return new DesembolsoResponse(c.getNumeroCredito(), titular, c.getMontoAprobado(), req.modalidad(),
                    destino == null ? null : destino.getNumeroCuenta(), hoy, primerVencimiento,
                    primera.getTotalCuota(), c.getEstado(), null, null);
        }

        // La cuenta que respalda el crédito también se bloquea: así un retiro de esa cuenta no se
        // cruza con el desembolso (Movimientos rechaza retiros de cuentas que garantizan créditos).
        if (s.getCuentaGarantia() != null
                && (destino == null || !s.getCuentaGarantia().getIdCuenta().equals(destino.getIdCuenta()))) {
            cuentas.findForUpdateByIdCuenta(s.getCuentaGarantia().getIdCuenta());
        }

        LocalDateTime ahora = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
        BigDecimal monto = c.getMontoAprobado();
        Integer haber = destino == null ? cuentasContables.caja() : cuentasContables.ahorros();
        AsientoContable asiento = contable.automatico(usuario, ahora,
                "DESEMBOLSO crédito " + c.getNumeroCredito() + " · " + req.modalidad(), c.getNumeroCredito(),
                List.of(new LineaContable(cuentasContables.cartera(), monto, BigDecimal.ZERO),
                        new LineaContable(haber, BigDecimal.ZERO, monto)));

        String comprobante = c.getNumeroCredito();
        if (destino != null) {
            BigDecimal saldoNuevo = Movimiento.calcularSaldo(destino, TipoMovimiento.DEPOSITO, monto);
            destino.setSaldo(saldoNuevo);
            cuentas.flush();
            Long idMovimiento = movimientos.reservarNumero();
            movimientos.insertar(new Movimiento(idMovimiento, destino, asiento, TipoMovimiento.DEPOSITO, monto, null,
                    "Desembolso crédito " + c.getNumeroCredito(), null));
            comprobante = idMovimiento.toString();
        }
        CreditoResponse previo = CreditoResponse.desde(c, false);
        c.desembolsar(req.modalidad(), destino, asiento.getIdAsiento(), hoy, s.getFrecuencia());
        creditos.sincronizar();
        bitacora.registrar("CREDITOS", "DESEMBOLSAR", "Credito", c.getIdCredito(), previo, CreditoResponse.desde(c, false));
        return new DesembolsoResponse(c.getNumeroCredito(), titular, monto, req.modalidad(),
                destino == null ? null : destino.getNumeroCuenta(), hoy, primera.getFechaVencimiento(),
                primera.getTotalCuota(), c.getEstado(), asiento.getNumeroAsiento(), comprobante);
    }

    // ---------------------------------------------------------------- RF-017

    /**
     * Cobra las siguientes N cuotas en orden cronológico, con mora si se pagan después del
     * vencimiento. Asiento: Debe caja = total; Haber cartera (capital), intereses y mora.
     */
    @Transactional
    public PagoCuotasResponse pagar(String numeroCredito, PagoCuotasRequest req) {
        Integer usuario = usuarioActual.id();
        Credito c = credito(numeroCredito, true);
        if (c.getEstado() != EstadoCredito.VIGENTE && c.getEstado() != EstadoCredito.VENCIDO) {
            throw new ReglaNegocioException("Solo se cobran créditos VIGENTE o VENCIDO", "numeroCredito");
        }
        LocalDate hoy = LocalDate.now();
        List<CuotaAmortizacion> porCobrar = c.cuotasPorCobrar();
        if (req.cuotas() > porCobrar.size()) {
            throw new ReglaNegocioException("El crédito solo tiene " + porCobrar.size() + " cuotas por cobrar", "cuotas");
        }
        List<CuotaAmortizacion> aPagar = porCobrar.subList(0, req.cuotas());
        boolean hayMora = aPagar.stream().anyMatch(q -> CalculoMora.diasMora(q.getFechaVencimiento(), hoy) > 0);
        BigDecimal tasaMora = hayMora ? parametros.valorVigente(CodigoParametro.TASA_MORA, hoy) : BigDecimal.ZERO;

        List<PagoCuotasResponse.Detalle> detalle = new ArrayList<>();
        BigDecimal capital = CERO, interes = CERO, mora = CERO;
        for (CuotaAmortizacion q : aPagar) {
            int dias = CalculoMora.diasMora(q.getFechaVencimiento(), hoy);
            BigDecimal valorMora = CalculoMora.valor(q.getCapital(), tasaMora, dias);
            detalle.add(new PagoCuotasResponse.Detalle(q.getNumeroCuota(), q.getFechaVencimiento(), q.getCapital(),
                    q.getInteres(), dias, valorMora, q.getTotalCuota().add(valorMora)));
            capital = capital.add(q.getCapital());
            interes = interes.add(q.getInteres());
            mora = mora.add(valorMora);
        }
        BigDecimal total = capital.add(interes).add(mora);
        Socio socio = c.getSolicitud().getSocio();
        String titular = socio.getNombres() + " " + socio.getApellidos();

        if (!Boolean.TRUE.equals(req.confirmar())) {
            return new PagoCuotasResponse(c.getNumeroCredito(), titular, hoy, detalle, capital, interes, mora, total,
                    c.getSaldoCapital().subtract(capital), c.getEstado(), null, null);
        }

        c.evaluarMora(hoy); // Figura 5: PENDIENTE → VENCIDA y VIGENTE → VENCIDO antes de cobrar
        var cuentasContables = configuracion.cuentas();
        List<LineaContable> lineas = new ArrayList<>();
        lineas.add(new LineaContable(cuentasContables.caja(), total, BigDecimal.ZERO));
        lineas.add(new LineaContable(cuentasContables.cartera(), BigDecimal.ZERO, capital));
        if (interes.signum() > 0) {
            lineas.add(new LineaContable(cuentasContables.intereses(), BigDecimal.ZERO, interes));
        }
        if (mora.signum() > 0) {
            lineas.add(new LineaContable(cuentasContables.mora(), BigDecimal.ZERO, mora));
        }
        LocalDateTime ahora = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
        String cuotasTexto = aPagar.get(0).getNumeroCuota() + (aPagar.size() > 1
                ? "-" + aPagar.get(aPagar.size() - 1).getNumeroCuota() : "");
        AsientoContable asiento = contable.automatico(usuario, ahora,
                "PAGO crédito " + c.getNumeroCredito() + " · cuota(s) " + cuotasTexto, c.getNumeroCredito(), lineas);
        String recibo = "REC-" + asiento.getNumeroAsiento();

        CreditoResponse previo = CreditoResponse.desde(c, false);
        for (int k = 0; k < aPagar.size(); k++) {
            var d = detalle.get(k);
            aPagar.get(k).pagar(hoy, d.diasMora(), d.mora(), recibo, asiento.getIdAsiento());
        }
        c.aplicarPago(capital);
        creditos.sincronizar();
        bitacora.registrar("CREDITOS", "PAGAR_CUOTAS", "Credito", c.getIdCredito(), previo,
                CreditoResponse.desde(c, false));
        return new PagoCuotasResponse(c.getNumeroCredito(), titular, hoy, detalle, capital, interes, mora, total,
                c.getSaldoCapital(), c.getEstado(), recibo, asiento.getNumeroAsiento());
    }

    // ---------------------------------------------------------------- apoyo

    private SolicitudCredito solicitud(String numero, boolean bloquear) {
        return creditos.solicitud(numero, bloquear)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe la solicitud " + numero));
    }

    private Credito credito(String numero, boolean bloquear) {
        return creditos.credito(numero, bloquear)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el crédito " + numero));
    }

    /** SOL-2026-000001, CRE-2026-000001 (máximo 20 caracteres del DDL). */
    static String numero(String prefijo, LocalDate fecha, Integer id) {
        return prefijo + "-" + fecha.getYear() + "-" + String.format("%06d", id);
    }

    private static String blancoANulo(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }
}
