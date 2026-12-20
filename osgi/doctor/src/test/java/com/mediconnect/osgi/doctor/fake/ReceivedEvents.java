package com.mediconnect.osgi.doctor.fake;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.mediconnect.api.event.EventTopics;

import org.osgi.service.event.Event;
import org.osgi.service.event.EventAdmin;

/** Keeps this module's event, like the Appointment module will receive it in Karaf. */
public class ReceivedEvents implements EventAdmin {

    private final List<Object> events = new CopyOnWriteArrayList<>();

    @Override
    public void sendEvent(Event event) {
        assertEquals(EventTopics.LEAVE_BLOCKED, event.getTopic());
        events.add(event.getProperty(EventTopics.PAYLOAD));
    }

    @Override
    public void postEvent(Event event) {
        throw new AssertionError("Use sendEvent, so the appointments are flagged before the doctor gets an answer");
    }

    public List<Object> all() {
        return List.copyOf(events);
    }
}
