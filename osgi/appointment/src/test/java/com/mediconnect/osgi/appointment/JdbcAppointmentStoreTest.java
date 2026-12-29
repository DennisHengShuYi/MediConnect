package com.mediconnect.osgi.appointment;

import org.junit.jupiter.api.Test;
import org.h2.jdbcx.JdbcDataSource;
import java.util.UUID;
import static com.mediconnect.osgi.appointment.AppointmentScenarios.*;

class JdbcAppointmentStoreTest {
    private Fixture fixture(){
        JdbcDataSource ds=new JdbcDataSource();
        ds.setURL("jdbc:h2:mem:"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1");
        return AppointmentScenarios.fixture(new JdbcAppointmentStore(ds));
    }
    @Test void bookingAndAvailability(){bookAndAvailability(fixture());}
    @Test void rescheduling(){reschedule(fixture());}
    @Test void cancellation(){cancel(fixture());}
    @Test void completionEvent(){complete(fixture());}
    @Test void reminders(){reminder(fixture());}
    @Test void flagging(){flag(fixture());}
    @Test void concurrentBooking() throws Exception{concurrent(fixture());}
}
