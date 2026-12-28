package com.mediconnect.spring.appointment;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static com.mediconnect.spring.appointment.AppointmentScenarios.*;

@DataJpaTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:appointment_jpa;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes=JpaAppointmentStoreTest.Configuration.class)
@Transactional(propagation=Propagation.NOT_SUPPORTED)
class JpaAppointmentStoreTest {
    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses=AppointmentEntity.class)
    @Import(JpaAppointmentStore.class)
    static class Configuration {}

    @Autowired AppointmentStore store;
    @Autowired JdbcTemplate sql;

    @BeforeEach void clear() {
        sql.update("DELETE FROM appointment_notification");
        sql.update("DELETE FROM appointment");
        sql.update("DELETE FROM appointment_guard");
    }
    private Fixture fixture() { return AppointmentScenarios.fixture(store); }
    @Test void bookingAndAvailability(){bookAndAvailability(fixture());}
    @Test void rescheduling(){reschedule(fixture());}
    @Test void cancellation(){cancel(fixture());}
    @Test void completionEvent(){complete(fixture());}
    @Test void reminders(){reminder(fixture());}
    @Test void flagging(){flag(fixture());}
    @Test void concurrentBooking() throws Exception { concurrent(fixture()); }
}
