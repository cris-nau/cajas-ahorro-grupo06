package com.grupo06.cajaahorro.model;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Tabla parametro del DDL (RF-004). Cada cambio es una fila nueva con su fecha de vigencia (AD-05):
 * las filas anteriores no se modifican, así las operaciones pasadas conservan su valor.
 * El código se guarda como texto (columna VARCHAR) y se valida contra CodigoParametro al registrar.
 */
@Entity
@Table(name = "parametro")
@Getter
@Setter
@NoArgsConstructor
public class Parametro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_parametro")
    private Integer idParametro;

    /** Usuario que registró el cambio. */
    @Column(name = "id_usuario", nullable = false)
    private Integer idUsuario;

    @Column(name = "codigo", nullable = false, length = 40)
    private String codigo;

    @Column(name = "nombre", nullable = false, length = 100)
    private String nombre;

    @Column(name = "valor", nullable = false, precision = 12, scale = 4)
    private BigDecimal valor;

    @Column(name = "fecha_vigencia", nullable = false)
    private LocalDate fechaVigencia;
}
