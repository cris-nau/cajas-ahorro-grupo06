package com.grupo06.cajaahorro.model;

import java.time.LocalDateTime;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Tabla bitacoraauditoria del DDL. Solo inserción: Hibernate nunca la actualiza (RNF-SEG-03, AD-03). */
@Entity
@Immutable
@Table(name = "bitacoraauditoria")
@Getter
@Setter
@NoArgsConstructor
public class BitacoraAuditoria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_bitacora")
    private Long idBitacora;

    @Column(name = "id_usuario", nullable = false)
    private Integer idUsuario;

    @Column(name = "fecha_hora", nullable = false)
    private LocalDateTime fechaHora;

    @Column(name = "modulo", nullable = false, length = 30)
    private String modulo;

    @Column(name = "accion", nullable = false, length = 50)
    private String accion;

    @Column(name = "entidad_afectada", nullable = false, length = 40)
    private String entidadAfectada;

    @Column(name = "id_registro_afectado")
    private Long idRegistroAfectado;

    @Column(name = "valor_previo", columnDefinition = "TEXT")
    private String valorPrevio;

    @Column(name = "valor_nuevo", columnDefinition = "TEXT")
    private String valorNuevo;
}
