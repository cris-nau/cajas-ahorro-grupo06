package com.grupo06.cajaahorro.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.hibernate.annotations.Immutable;

import com.grupo06.cajaahorro.exception.ReglaNegocioException;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Immutable
@Table(name = "movimiento")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Movimiento {

    @Id
    @Column(name = "id_movimiento")
    private Long idMovimiento;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_cuenta", nullable = false)
    private Cuenta cuenta;

    @Column(name = "id_usuario", nullable = false)
    private Integer idUsuario;

    @Column(name = "id_tipo_aportacion")
    private Integer idTipoAportacion;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_asiento", nullable = false, unique = true)
    private AsientoContable asiento;

    @Column(name = "numero_comprobante", nullable = false, unique = true, length = 20)
    private String numeroComprobante;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_movimiento", nullable = false, length = 10)
    private TipoMovimiento tipoMovimiento;

    @Column(name = "fecha_hora", nullable = false)
    private LocalDateTime fechaHora;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal monto;

    @Column(name = "saldo_posterior", nullable = false, precision = 12, scale = 2)
    private BigDecimal saldoPosterior;

    @Column(length = 200)
    private String concepto;

    @Column(length = 7)
    private String periodo;

    public Movimiento(Long id, Cuenta cuenta, AsientoContable asiento, TipoMovimiento tipo,
                      BigDecimal monto, Integer tipoAportacion, String concepto, String periodo) {
        this.idMovimiento = id;
        this.numeroComprobante = id.toString();
        this.cuenta = cuenta;
        this.asiento = asiento;
        this.idUsuario = asiento.getIdUsuario();
        this.fechaHora = asiento.getFechaHora();
        this.tipoMovimiento = tipo;
        this.monto = monto;
        this.saldoPosterior = cuenta.getSaldo();
        this.idTipoAportacion = tipoAportacion;
        this.concepto = concepto;
        this.periodo = periodo;
    }

    public static BigDecimal calcularSaldo(Cuenta cuenta, TipoMovimiento tipo, BigDecimal monto) {
        if (monto == null || monto.signum() <= 0 || monto.scale() > 2 || monto.precision() - monto.scale() > 10) {
            throw new ReglaNegocioException("Indique un monto positivo de hasta 10 enteros y 2 decimales", "monto");
        }
        BigDecimal saldo = cuenta.getSaldo();
        if (tipo == TipoMovimiento.RETIRO) {
            if (monto.compareTo(saldo.subtract(cuenta.getSaldoPignorado())) > 0) {
                throw new ReglaNegocioException("El monto supera el saldo disponible", "monto");
            }
            return saldo.subtract(monto);
        }
        BigDecimal nuevo = saldo.add(monto);
        if (nuevo.compareTo(new BigDecimal("9999999999.99")) > 0) {
            throw new ReglaNegocioException("El saldo excedería la capacidad de la cuenta", "monto");
        }
        return nuevo;
    }
}
