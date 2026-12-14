package com.mediconnect.osgi.user.fake;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.mediconnect.api.event.DoctorApprovedEvent;
import com.mediconnect.api.event.DoctorDeactivatedEvent;
import com.mediconnect.api.event.EventTopics;

import org.osgi.service.event.Event;
import org.osgi.service.event.EventAdmin;

/** Keeps this module's events, like the Doctor and Appointment modules will receive them in Karaf. */
public class ReceivedEvents implements EventAdmin {

    private static final Map<Class<?>, String> TOPICS = Map.of(
            DoctorApprovedEvent.class, EventTopics.DOCTOR_APPROVED,
            DoctorDeactivatedEvent.class, EventTopics.DOCTOR_DEACTIVATED);

    private final List<Object> events = new CopyOnWriteArrayList<>();

    @Override
    public void sendEvent(Event event) {
        Object payload = event.getProperty(EventTopics.PAYLOAD);
        assertEquals(TOPICS.get(payload.getClass()), event.getTopic());
        events.add(payload);
    }

    @Override
    public void postEvent(Event event) {
        throw new AssertionError("Use sendEvent, so the other module is finished before the admin gets an answer");
    }

    public List<Object> all() {
        return List.copyOf(events);
    }

    public void clear() {
        events.clear();
    }
}
