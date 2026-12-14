package com.grupo06.cajaahorro.model;

import java.math.BigDecimal;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Tabla tipoaportacion del DDL (RF-007). Si esMontoFijo es true, montoMinimo es el valor exacto
 * que se debe aportar (así lo lee el módulo de movimientos).
 */
@Entity
@Table(name = "tipoaportacion")
@Getter
@Setter
@NoArgsConstructor
public class TipoAportacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_tipo_aportacion")
    private Integer idTipoAportacion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_cuenta_contable", nullable = false)
    private PlanCuentas cuentaContable;

    @Column(name = "nombre", nullable = false, unique = true, length = 60)
    private String nombre;

    @Enumerated(EnumType.STRING)
    @Column(name = "categoria", nullable = false, length = 15)
    private CategoriaAportacion categoria;

    @Enumerated(EnumType.STRING)
    @Column(name = "periodicidad", nullable = false, length = 15)
    private Periodicidad periodicidad;

    @Column(name = "monto_minimo", nullable = false, precision = 12, scale = 2)
    private BigDecimal montoMinimo;

    @Column(name = "es_monto_fijo", nullable = false)
    private boolean esMontoFijo;

    @Column(name = "permite_retiro", nullable = false)
    private boolean permiteRetiro;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 10)
    private EstadoRegistro estado;
}
