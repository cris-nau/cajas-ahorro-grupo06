package com.grupo06.cajaahorro.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.Immutable;

import com.grupo06.cajaahorro.exception.ReglaNegocioException;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Agregado de solo inserción. Las correcciones se registran con otro asiento (RD-05). */
@Entity
@Immutable
@Table(name = "asientocontable")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AsientoContable {

    @Id
    @Column(name = "id_asiento")
    private Long idAsiento;

    @Column(name = "id_usuario", nullable = false)
    private Integer idUsuario;

    @Column(name = "id_asiento_reversado", unique = true)
    private Long idAsientoReversado;

    @Column(name = "numero_asiento", nullable = false, unique = true)
    private Long numeroAsiento;

    @Column(name = "fecha_hora", nullable = false)
    private LocalDateTime fechaHora;

    @Column(nullable = false, length = 200)
    private String glosa;

    @Column(length = 50)
    private String referencia;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_asiento", nullable = false, length = 15)
    private TipoAsiento tipoAsiento;

    @OneToMany(mappedBy = "asiento", cascade = CascadeType.PERSIST)
    @Immutable
    @OrderBy("linea ASC")
    private List<DetalleAsiento> lineas = new ArrayList<>();

    public AsientoContable(Long numero, Integer usuario, LocalDateTime fechaHora, String glosa,
                           String referencia, TipoAsiento tipo) {
        if (usuario == null || usuario <= 0 || fechaHora == null) {
            throw new ReglaNegocioException("El asiento requiere operador identificado y fecha de operación");
        }
        if (glosa == null || glosa.isBlank() || glosa.length() > 200) {
            throw new ReglaNegocioException("Indique una glosa de hasta 200 caracteres", "glosa");
        }
        if ((tipo == TipoAsiento.AUTOMATICO && (referencia == null || referencia.isBlank()))
                || (referencia != null && referencia.length() > 50)) {
            throw new ReglaNegocioException("Indique una referencia válida de hasta 50 caracteres", "referencia");
        }
        this.idAsiento = numero;
        this.numeroAsiento = numero;
        this.idUsuario = usuario;
        this.fechaHora = fechaHora;
        this.glosa = glosa;
        this.referencia = referencia;
        this.tipoAsiento = tipo;
    }

    public List<DetalleAsiento> getLineas() {
        return List.copyOf(lineas);
    }

    public void agregarLinea(Integer idCuenta, BigDecimal debe, BigDecimal haber) {
        if (lineas.size() == Short.MAX_VALUE) {
            throw new ReglaNegocioException("Un asiento admite hasta 32767 líneas", "lineas");
        }
        lineas.add(new DetalleAsiento(this, (short) (lineas.size() + 1), idCuenta, debe, haber));
    }

    public BigDecimal totalDebe() {
        return lineas.stream().map(DetalleAsiento::getDebe).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal totalHaber() {
        return lineas.stream().map(DetalleAsiento::getHaber).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public boolean estaCuadrado() {
        BigDecimal debe = totalDebe();
        return lineas.size() >= 2 && debe.signum() > 0 && debe.compareTo(totalHaber()) == 0;
    }

    public AsientoContable generarReverso(Long numero, Integer usuario, LocalDateTime fecha) {
        if (tipoAsiento != TipoAsiento.ADMINISTRATIVO) {
            throw new ReglaNegocioException("El reverso directo solo admite asientos administrativos");
        }
        AsientoContable reverso = new AsientoContable(numero, usuario, fecha, "Reverso del asiento " + numeroAsiento,
                numeroAsiento.toString(), TipoAsiento.REVERSO);
        reverso.idAsientoReversado = idAsiento;
        for (DetalleAsiento linea : lineas) {
            reverso.agregarLinea(linea.getIdCuentaContable(), linea.getHaber(), linea.getDebe());
        }
        return reverso;
    }
}
