package com.grupo06.cajaahorro.model;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.grupo06.cajaahorro.exception.ReglaNegocioException;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Tabla cuotaamortizacion del DDL (RF-015, RF-017). Estados PENDIENTE, VENCIDA y PAGADA. */
@Entity
@Table(name = "cuotaamortizacion",
        uniqueConstraints = @UniqueConstraint(columnNames = {"id_credito", "numero_cuota"}))
@Getter
@Setter
@NoArgsConstructor
public class CuotaAmortizacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_cuota")
    private Long idCuota;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_credito", nullable = false)
    private Credito credito;

    @Column(name = "id_asiento_pago")
    private Long idAsientoPago;

    @Column(name = "numero_cuota", nullable = false)
    private Short numeroCuota;

    @Column(name = "fecha_vencimiento", nullable = false)
    private LocalDate fechaVencimiento;

    @Column(name = "capital", nullable = false, precision = 12, scale = 2)
    private BigDecimal capital;

    @Column(name = "interes", nullable = false, precision = 12, scale = 2)
    private BigDecimal interes;

    @Column(name = "total_cuota", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalCuota;

    @Column(name = "saldo_capital", nullable = false, precision = 12, scale = 2)
    private BigDecimal saldoCapital;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 10)
    private EstadoCuota estado;

    @Column(name = "fecha_pago")
    private LocalDate fechaPago;

    @Column(name = "dias_mora", nullable = false)
    private Short diasMora;

    @Column(name = "valor_mora", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorMora;

    @Column(name = "numero_recibo", length = 20)
    private String numeroRecibo;

    CuotaAmortizacion(Credito credito, TablaAmortizacion.Fila fila) {
        this.credito = credito;
        this.numeroCuota = (short) fila.numero();
        this.fechaVencimiento = fila.vencimiento();
        this.capital = fila.capital();
        this.interes = fila.interes();
        this.totalCuota = fila.total();
        this.saldoCapital = fila.saldo();
        this.estado = EstadoCuota.PENDIENTE;
        this.diasMora = 0;
        this.valorMora = BigDecimal.ZERO.setScale(2);
    }

    /** Figura 5: PENDIENTE → VENCIDA cuando la fecha actual supera el vencimiento. */
    void marcarVencidaSiCorresponde(LocalDate fecha) {
        if (estado == EstadoCuota.PENDIENTE && fecha.isAfter(fechaVencimiento)) {
            estado = EstadoCuota.VENCIDA;
        }
    }

    /** Figura 5: PENDIENTE o VENCIDA → PAGADA, guardando la mora cobrada y el recibo. */
    public void pagar(LocalDate fecha, int dias, BigDecimal mora, String recibo, Long idAsiento) {
        if (estado == EstadoCuota.PAGADA) {
            throw new ReglaNegocioException("La cuota " + numeroCuota + " ya está pagada", "cuotas");
        }
        this.estado = EstadoCuota.PAGADA;
        this.fechaPago = fecha;
        this.diasMora = (short) dias;
        this.valorMora = mora;
        this.numeroRecibo = recibo;
        this.idAsientoPago = idAsiento;
    }
}
