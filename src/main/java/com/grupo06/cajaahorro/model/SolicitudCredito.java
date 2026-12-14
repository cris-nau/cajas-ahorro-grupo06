package com.grupo06.cajaahorro.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.grupo06.cajaahorro.exception.ReglaNegocioException;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Tabla solicitudcredito del DDL (RF-013, RF-014). El id se reserva antes de insertar para armar
 * el número visible de la solicitud. Una vez resuelta, la solicitud queda bloqueada.
 */
@Entity
@Table(name = "solicitudcredito")
@Getter
@Setter
@NoArgsConstructor
public class SolicitudCredito {

    @Id
    @Column(name = "id_solicitud")
    private Integer idSolicitud;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_socio", nullable = false)
    private Socio socio;

    @Column(name = "id_usuario_registra", nullable = false)
    private Integer idUsuarioRegistra;

    @Column(name = "id_usuario_resuelve")
    private Integer idUsuarioResuelve;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_socio_garante")
    private Socio garante;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_cuenta_garantia")
    private Cuenta cuentaGarantia;

    @Column(name = "numero_solicitud", nullable = false, unique = true, length = 20)
    private String numeroSolicitud;

    @Column(name = "monto_solicitado", nullable = false, precision = 12, scale = 2)
    private BigDecimal montoSolicitado;

    @Column(name = "numero_cuotas", nullable = false)
    private Short numeroCuotas;

    @Enumerated(EnumType.STRING)
    @Column(name = "frecuencia", nullable = false, length = 15)
    private FrecuenciaPago frecuencia;

    @Column(name = "destino", nullable = false, length = 200)
    private String destino;

    @Column(name = "fecha_solicitud", nullable = false)
    private LocalDateTime fechaSolicitud;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 25)
    private EstadoSolicitud estado;

    @Column(name = "dictamen", length = 500)
    private String dictamen;

    @Column(name = "fecha_resolucion")
    private LocalDateTime fechaResolucion;

    /** RF-014: solo una solicitud pendiente se resuelve, y nunca dos veces. */
    public void resolver(EstadoSolicitud decision, Integer usuario, String dictamen, LocalDateTime fecha) {
        if (estado != EstadoSolicitud.PENDIENTE_EVALUACION) {
            throw new ReglaNegocioException("La solicitud ya fue resuelta y no admite cambios", "numeroSolicitud");
        }
        if (decision == null || decision == EstadoSolicitud.PENDIENTE_EVALUACION) {
            throw new ReglaNegocioException("La decisión debe ser APROBADO o RECHAZADO", "decision");
        }
        if (dictamen == null || dictamen.isBlank()) {
            throw new ReglaNegocioException("El dictamen es obligatorio", "dictamen");
        }
        this.estado = decision;
        this.idUsuarioResuelve = usuario;
        this.dictamen = dictamen.trim();
        this.fechaResolucion = fecha;
    }
}
