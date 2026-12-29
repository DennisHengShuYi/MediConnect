package com.mediconnect.osgi.appointment;

import com.mediconnect.api.*;
import com.mediconnect.api.event.*;
import javax.sql.DataSource;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.osgi.service.component.annotations.*;
import org.osgi.service.event.*;
import org.slf4j.LoggerFactory;

@Component(service={IAppointmentService.class, EventHandler.class}, immediate=true,
        property={"event.topics="+EventTopics.LEAVE_BLOCKED, "event.topics="+EventTopics.DOCTOR_DEACTIVATED})
public class AppointmentServiceImpl extends AppointmentLogic implements EventHandler {
    private final AtomicReference<IDoctorService> doctorRef;
    private final ScheduledExecutorService scheduler;

    @Activate
    public AppointmentServiceImpl(
            @Reference(name="database", target="(osgi.jndi.service.name=mediconnect)") DataSource database,
            @Reference(name="users") IUserService users,
            @Reference(name="events") EventAdmin events) {
        this(new JdbcAppointmentStore(database),users,new AtomicReference<>(),events,Clock.systemDefaultZone());
    }
    AppointmentServiceImpl(AppointmentStore store, IUserService users, AtomicReference<IDoctorService> doctors,
            EventAdmin events, Clock clock) {
        super(store,users,doctors::get,e -> events.sendEvent(new Event(EventTopics.APPOINTMENT_COMPLETED,
                Map.of(EventTopics.PAYLOAD,e))),clock);
        doctorRef=doctors;
        scheduler=Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t=new Thread(r,"mediconnect-appointment-reminders"); t.setDaemon(true); return t;
        });
        scheduler.scheduleWithFixedDelay(() -> {
            try { sendReminders(); }
            catch (RuntimeException e) { LoggerFactory.getLogger(AppointmentServiceImpl.class).error("Reminder job failed",e); }
        },1,60,TimeUnit.MINUTES);
    }
    @Reference(name="doctors", cardinality=ReferenceCardinality.OPTIONAL, policy=ReferencePolicy.DYNAMIC)
    public void bindDoctors(IDoctorService doctor) { doctorRef.set(doctor); }
    public void unbindDoctors(IDoctorService doctor) { doctorRef.compareAndSet(doctor,null); }

    @Override public void handleEvent(Event event) {
        Object payload=event.getProperty(EventTopics.PAYLOAD);
        if (payload instanceof LeaveBlockedEvent e) flagAppointments(e.doctorId(),e.startDate(),e.endDate());
        else if (payload instanceof DoctorDeactivatedEvent e) flagAppointments(e.doctorId(),null,null);
    }
    @Deactivate
    public void stop() { scheduler.shutdownNow(); }
}
