package com.grupo06.cajaahorro.model;

import java.math.BigDecimal;

import org.hibernate.annotations.Immutable;

import com.grupo06.cajaahorro.exception.ReglaNegocioException;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Immutable
@Table(name = "detalleasiento", uniqueConstraints = @UniqueConstraint(columnNames = {"id_asiento", "linea"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DetalleAsiento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle")
    private Long idDetalle;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_asiento", nullable = false)
    private AsientoContable asiento;

    @Column(name = "id_cuenta_contable", nullable = false)
    private Integer idCuentaContable;

    @Column(nullable = false)
    private short linea;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal debe;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal haber;

    DetalleAsiento(AsientoContable asiento, short linea, Integer cuenta, BigDecimal debe, BigDecimal haber) {
        if (cuenta == null || cuenta <= 0) {
            throw new ReglaNegocioException("Indique una cuenta contable válida", "lineas");
        }
        if (!importeValido(debe) || !importeValido(haber) || debe.signum() == haber.signum()) {
            throw new ReglaNegocioException(
                    "Cada línea debe tener un importe positivo de hasta dos decimales en un solo lado y cero en el otro",
                    "lineas");
        }
        this.asiento = asiento;
        this.linea = linea;
        this.idCuentaContable = cuenta;
        this.debe = debe.setScale(2);
        this.haber = haber.setScale(2);
    }

    private static boolean importeValido(BigDecimal monto) {
        return monto != null && monto.signum() >= 0 && monto.scale() <= 2
                && monto.compareTo(new BigDecimal("9999999999.99")) <= 0;
    }
}
