package com.mediconnect.spring.appointment;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.List;
import java.util.function.Function;

@Repository
class JpaAppointmentStore implements AppointmentStore {
    @PersistenceContext private EntityManager em;
    private final TransactionTemplate readTx;
    private final TransactionTemplate writeTx;

    JpaAppointmentStore(PlatformTransactionManager manager) {
        readTx = new TransactionTemplate(manager);
        readTx.setReadOnly(true);
        readTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        writeTx = new TransactionTemplate(manager);
        writeTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        writeTx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }
    public <T> T read(Function<Session,T> work) {
        return readTx.execute(status -> work.apply(new JpaSession()));
    }
    public <T> T write(Function<Session,T> work) {
        return writeTx.execute(status -> {
            // MySQL obtains an exclusive row lock, held until the transaction ends.
            em.createNativeQuery("INSERT INTO appointment_guard (id) VALUES (1) ON DUPLICATE KEY UPDATE id=id").executeUpdate();
            return work.apply(new JpaSession());
        });
    }
    private class JpaSession implements Session {
        public List<Appointment> appointments() {
            return em.createQuery("SELECT a FROM AppointmentEntity a", AppointmentEntity.class)
                    .getResultList().stream().map(AppointmentEntity::data).toList();
        }
        public Appointment save(Appointment a) {
            AppointmentEntity e = a.id() == null ? new AppointmentEntity() : em.find(AppointmentEntity.class, a.id());
            e.apply(a);
            if (a.id() == null) em.persist(e);
            em.flush();
            return e.data();
        }
        public List<Notice> notifications(Long patientId) {
            return em.createQuery("SELECT n FROM NotificationEntity n WHERE n.patientId=:patient", NotificationEntity.class)
                    .setParameter("patient",patientId).getResultList().stream().map(NotificationEntity::data).toList();
        }
        public Notice save(Notice n) {
            NotificationEntity e = n.id() == null ? new NotificationEntity() : em.find(NotificationEntity.class, n.id());
            e.apply(n);
            if (n.id() == null) em.persist(e);
            em.flush();
            return e.data();
        }
    }
}
