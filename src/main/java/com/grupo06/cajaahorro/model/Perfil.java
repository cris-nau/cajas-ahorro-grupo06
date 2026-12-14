package com.grupo06.cajaahorro.model;

import java.util.Arrays;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Tabla perfil del DDL (RF-002). La matriz de permisos se guarda en la columna permisos
 * como texto: "SOCIOS:CONSULTAR,SOCIOS:REGISTRAR,...".
 */
@Entity
@Table(name = "perfil")
@Getter
@Setter
@NoArgsConstructor
public class Perfil {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_perfil")
    private Integer idPerfil;

    @Column(name = "nombre", nullable = false, unique = true, length = 50)
    private String nombre;

    @Column(name = "descripcion", length = 200)
    private String descripcion;

    @Column(name = "permisos", nullable = false, columnDefinition = "TEXT")
    private String permisos;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 10)
    private EstadoRegistro estado;

    /** Permisos como lista plana MODULO:ACCION (se usan como autoridades de Spring Security). */
    public Set<String> listaPermisos() {
        if (permisos == null || permisos.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(permisos.split(","))
                .map(String::trim)
                .filter(p -> !p.isEmpty())
                .collect(Collectors.toCollection(TreeSet::new));
    }

    /** Permisos agrupados por módulo, para mostrarlos como matriz. */
    public Map<Modulo, Set<Accion>> matrizPermisos() {
        Map<Modulo, Set<Accion>> matriz = new EnumMap<>(Modulo.class);
        for (String p : listaPermisos()) {
            String[] partes = p.split(":");
            if (partes.length == 2) {
                try {
                    matriz.computeIfAbsent(Modulo.valueOf(partes[0]), m -> EnumSet.noneOf(Accion.class))
                            .add(Accion.valueOf(partes[1]));
                } catch (IllegalArgumentException ignorado) {
                    // permiso desconocido: se ignora para no romper el acceso del resto
                }
            }
        }
        return matriz;
    }

    public void asignarMatriz(Map<Modulo, ? extends Collection<Accion>> matriz) {
        this.permisos = matriz.entrySet().stream()
                .flatMap(e -> e.getValue().stream().map(a -> e.getKey().permiso(a)))
                .collect(Collectors.toCollection(TreeSet::new))
                .stream().collect(Collectors.joining(","));
    }
}
