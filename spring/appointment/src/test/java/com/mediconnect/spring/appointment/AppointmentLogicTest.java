package com.mediconnect.spring.appointment;

import org.junit.jupiter.api.Test;
import static com.mediconnect.spring.appointment.AppointmentScenarios.*;

class AppointmentLogicTest {
    private Fixture fixture(){return AppointmentScenarios.fixture(new MemoryStore());}
    @Test void bookingAndAvailability(){bookAndAvailability(fixture());}
    @Test void availabilityBoundaries(){AppointmentScenarios.availabilityBoundaries(fixture());}
    @Test void rescheduling(){reschedule(fixture());}
    @Test void cancellation(){cancel(fixture());}
    @Test void completionEvent(){complete(fixture());}
    @Test void noShowAndHistory(){noShow(fixture());}
    @Test void remindersAndReadNotice(){reminder(fixture());}
    @Test void leaveAndDeactivation(){flag(fixture());}
    @Test void cancelledDoesNotRemind(){cancelledReminder(fixture());}
    @Test void concurrentBooking() throws Exception{concurrent(fixture());}
}
