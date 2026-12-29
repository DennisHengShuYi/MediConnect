package com.mediconnect.spring.appointment;

import com.mediconnect.api.*;
import com.mediconnect.api.event.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;
import java.time.Clock;

@Service
public class AppointmentServiceImpl extends AppointmentLogic {
    public AppointmentServiceImpl(AppointmentStore store, IUserService users,
            ObjectProvider<IDoctorService> doctors, ApplicationEventPublisher publisher) {
        super(store, users, doctors::getIfAvailable, publisher::publishEvent, Clock.systemDefaultZone());
    }

    @TransactionalEventListener(fallbackExecution=true)
    public void onLeave(LeaveBlockedEvent event) {
        flagAppointments(event.doctorId(), event.startDate(), event.endDate());
    }

    @TransactionalEventListener(fallbackExecution=true)
    public void onDeactivated(DoctorDeactivatedEvent event) {
        flagAppointments(event.doctorId(), null, null);
    }

    /** UC3.6. Runs once an hour; duplicates are prevented by the persisted reminded flag. */
    @Scheduled(fixedDelay=3600000, initialDelay=60000)
    public void runReminderJob() { sendReminders(); }
}
