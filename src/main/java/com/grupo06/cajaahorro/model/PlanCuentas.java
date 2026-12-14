package com.grupo06.cajaahorro.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Tabla plancuentas del DDL (RF-003): cuentas jerárquicas con contrapartida automática. */
@Entity
@Table(name = "plancuentas")
@Getter
@Setter
@NoArgsConstructor
public class PlanCuentas {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_cuenta_contable")
    private Integer idCuentaContable;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_cuenta_padre")
    private PlanCuentas padre;

    /** Cuenta que se usa al otro lado del asiento automático (por ejemplo, Caja). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_cuenta_contrapartida")
    private PlanCuentas contrapartida;

    @Column(name = "codigo", nullable = false, unique = true, length = 20)
    private String codigo;

    @Column(name = "nombre", nullable = false, length = 100)
    private String nombre;

    @Column(name = "nivel", nullable = false)
    private Short nivel;

    @Enumerated(EnumType.STRING)
    @Column(name = "naturaleza", nullable = false, length = 10)
    private Naturaleza naturaleza;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 10)
    private EstadoRegistro estado;
}
