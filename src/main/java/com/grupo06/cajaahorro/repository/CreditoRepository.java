package com.grupo06.cajaahorro.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.grupo06.cajaahorro.model.Credito;
import com.grupo06.cajaahorro.model.EstadoCredito;
import com.grupo06.cajaahorro.model.EstadoSolicitud;
import com.grupo06.cajaahorro.model.SolicitudCredito;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;

/**
 * Persistencia del Módulo 4 (RF-013 a RF-017). Los id SERIAL se reservan antes de insertar para
 * armar los números visibles (SOL-AAAA-000001, CRE-AAAA-000001), igual que los asientos.
 * Las escrituras bloquean la fila (SELECT ... FOR UPDATE) para evitar dos resoluciones,
 * desembolsos o pagos simultáneos del mismo registro (AD-02).
 */
@Repository
@RequiredArgsConstructor
public class CreditoRepository {

    private final EntityManager em;
    private final JdbcClient jdbc;

    public Integer reservarIdSolicitud() {
        return jdbc.sql("SELECT nextval(pg_get_serial_sequence('solicitudcredito', 'id_solicitud'))")
                .query(Integer.class).single();
    }

    public Integer reservarIdCredito() {
        return jdbc.sql("SELECT nextval(pg_get_serial_sequence('credito', 'id_credito'))")
                .query(Integer.class).single();
    }

    public void insertar(Object entidad) {
        em.persist(entidad);
        em.flush();
    }

    /**
     * Con bloquear=true solo se bloquea la fila de la solicitud (no la del socio), para no cruzar
     * bloqueos con los depósitos y retiros, que bloquean cuenta y luego socio.
     */
    public Optional<SolicitudCredito> solicitud(String numero, boolean bloquear) {
        Integer id = em.createQuery("select s.idSolicitud from SolicitudCredito s where s.numeroSolicitud = :numero",
                Integer.class).setParameter("numero", numero).getSingleResultOrNull();
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(bloquear ? em.find(SolicitudCredito.class, id, LockModeType.PESSIMISTIC_WRITE)
                : em.find(SolicitudCredito.class, id));
    }

    public List<SolicitudCredito> solicitudes(EstadoSolicitud estado) {
        return em.createQuery("""
                        select s from SolicitudCredito s join fetch s.socio
                        where (:estado is null or s.estado = :estado)
                        order by s.fechaSolicitud, s.idSolicitud
                        """, SolicitudCredito.class)
                .setParameter("estado", estado).getResultList();
    }

    public boolean tieneSolicitudPendiente(Integer idSocio) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM solicitudcredito
                    WHERE id_socio = ? AND estado = 'PENDIENTE_EVALUACION')
                """).param(idSocio).query(Boolean.class).single();
    }

    /** "Sin impedimentos" (RF-013): el socio no tiene un crédito VENCIDO ni cuotas atrasadas. */
    public boolean tieneCreditoEnMora(Integer idSocio, LocalDate hoy) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM credito c JOIN solicitudcredito s USING (id_solicitud)
                    LEFT JOIN cuotaamortizacion q ON q.id_credito = c.id_credito
                        AND q.estado <> 'PAGADA' AND q.fecha_vencimiento < ?
                    WHERE s.id_socio = ? AND (c.estado = 'VENCIDO'
                        OR (c.estado = 'VIGENTE' AND q.id_cuota IS NOT NULL)))
                """).param(hoy).param(idSocio).query(Boolean.class).single();
    }

    /** Crédito con sus cuotas; con bloquear=true toma la fila del crédito en exclusiva. */
    public Optional<Credito> credito(String numero, boolean bloquear) {
        Integer id = em.createQuery("select c.idCredito from Credito c where c.numeroCredito = :numero",
                Integer.class).setParameter("numero", numero).getSingleResultOrNull();
        if (id == null) {
            return Optional.empty();
        }
        Credito credito = bloquear ? em.find(Credito.class, id, LockModeType.PESSIMISTIC_WRITE)
                : em.find(Credito.class, id);
        if (credito != null) {
            credito.getCuotas().size(); // carga las cuotas dentro de la transacción
        }
        return Optional.ofNullable(credito);
    }

    public List<Credito> creditos(String cedula, EstadoCredito estado) {
        return em.createQuery("""
                        select c from Credito c join fetch c.solicitud s join fetch s.socio so
                        where (:cedula is null or so.cedula = :cedula)
                          and (:estado is null or c.estado = :estado)
                        order by c.idCredito
                        """, Credito.class)
                .setParameter("cedula", cedula).setParameter("estado", estado).getResultList();
    }

    public List<Credito> creditosDelSocio(Integer idSocio) {
        return em.createQuery("""
                        select c from Credito c join fetch c.solicitud s
                        where s.socio.idSocio = :socio order by c.idCredito
                        """, Credito.class)
                .setParameter("socio", idSocio).getResultList();
    }

    public void sincronizar() {
        em.flush();
    }
}
