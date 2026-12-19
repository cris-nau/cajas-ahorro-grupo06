package com.grupo06.cajaahorro.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.grupo06.cajaahorro.exception.ReglaNegocioException;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Tabla credito del DDL (RF-014 a RF-017). Guarda su propia tasa (AD-05): un cambio posterior del
 * parámetro no afecta a créditos ya aprobados. Estados según la Figura 5 del SDD.
 */
@Entity
@Table(name = "credito")
@Getter
@Setter
@NoArgsConstructor
public class Credito {

    @Id
    @Column(name = "id_credito")
    private Integer idCredito;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_solicitud", nullable = false, unique = true)
    private SolicitudCredito solicitud;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_cuenta_desembolso")
    private Cuenta cuentaDesembolso;

    @Column(name = "id_asiento_desembolso", unique = true)
    private Long idAsientoDesembolso;

    @Column(name = "numero_credito", nullable = false, unique = true, length = 20)
    private String numeroCredito;

    @Column(name = "monto_aprobado", nullable = false, precision = 12, scale = 2)
    private BigDecimal montoAprobado;

    @Column(name = "tasa_interes", nullable = false, precision = 7, scale = 4)
    private BigDecimal tasaInteres;

    @Column(name = "fecha_base", nullable = false)
    private LocalDate fechaBase;

    @Enumerated(EnumType.STRING)
    @Column(name = "modalidad_entrega", length = 15)
    private ModalidadEntrega modalidadEntrega;

    @Column(name = "fecha_desembolso")
    private LocalDate fechaDesembolso;

    @Column(name = "saldo_capital", nullable = false, precision = 12, scale = 2)
    private BigDecimal saldoCapital;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 10)
    private EstadoCredito estado;

    @OneToMany(mappedBy = "credito", cascade = CascadeType.PERSIST)
    @OrderBy("numeroCuota ASC")
    private List<CuotaAmortizacion> cuotas = new ArrayList<>();

    /** RF-015: crea las cuotas PENDIENTE a partir de la tabla calculada. */
    public void asignarTabla(List<TablaAmortizacion.Fila> filas) {
        if (!cuotas.isEmpty()) {
            throw new ReglaNegocioException("El crédito ya tiene tabla de amortización");
        }
        filas.forEach(f -> cuotas.add(new CuotaAmortizacion(this, f)));
    }

    /**
     * RF-016: APROBADO → VIGENTE. Los vencimientos se fijan desde la fecha real de entrega, sin
     * cambiar capital ni interés de cada cuota.
     */
    public void desembolsar(ModalidadEntrega modalidad, Cuenta cuenta, Long idAsiento, LocalDate fecha,
                            FrecuenciaPago frecuencia) {
        if (estado != EstadoCredito.APROBADO || idAsientoDesembolso != null) {
            throw new ReglaNegocioException("Solo se desembolsa una vez un crédito en estado APROBADO", "numeroCredito");
        }
        this.modalidadEntrega = modalidad;
        this.cuentaDesembolso = cuenta;
        this.idAsientoDesembolso = idAsiento;
        this.fechaDesembolso = fecha;
        this.fechaBase = fecha;
        cuotas.forEach(c -> c.setFechaVencimiento(frecuencia.vencimiento(fecha, c.getNumeroCuota())));
        this.estado = EstadoCredito.VIGENTE;
    }

    /** Figura 5: VIGENTE → VENCIDO cuando alguna cuota pendiente pasó su vencimiento. */
    public void evaluarMora(LocalDate fecha) {
        if (estado != EstadoCredito.VIGENTE && estado != EstadoCredito.VENCIDO) {
            return;
        }
        cuotas.forEach(c -> c.marcarVencidaSiCorresponde(fecha));
        actualizarEstado();
    }

    /** Cuotas por cobrar, en orden cronológico (RF-017). */
    public List<CuotaAmortizacion> cuotasPorCobrar() {
        return cuotas.stream().filter(c -> c.getEstado() != EstadoCuota.PAGADA)
                .sorted(Comparator.comparing(CuotaAmortizacion::getNumeroCuota)).toList();
    }

    /** RF-017: descuenta el capital exacto y pasa a CANCELADO al saldar la última cuota. */
    public void aplicarPago(BigDecimal capital) {
        if (estado != EstadoCredito.VIGENTE && estado != EstadoCredito.VENCIDO) {
            throw new ReglaNegocioException("Solo se cobran créditos VIGENTE o VENCIDO", "numeroCredito");
        }
        BigDecimal nuevo = saldoCapital.subtract(capital);
        if (nuevo.signum() < 0) {
            throw new ReglaNegocioException("El pago supera el capital pendiente", "cuotas");
        }
        saldoCapital = nuevo;
        actualizarEstado();
    }

    private void actualizarEstado() {
        if (saldoCapital.signum() == 0 && cuotasPorCobrar().isEmpty()) {
            estado = EstadoCredito.CANCELADO;
        } else {
            boolean vencida = cuotas.stream().anyMatch(c -> c.getEstado() == EstadoCuota.VENCIDA);
            estado = vencida ? EstadoCredito.VENCIDO : EstadoCredito.VIGENTE;
        }
    }
}
