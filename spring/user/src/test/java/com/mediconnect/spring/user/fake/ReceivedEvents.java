package com.mediconnect.spring.user.fake;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.mediconnect.api.event.DoctorApprovedEvent;
import com.mediconnect.api.event.DoctorDeactivatedEvent;

import org.springframework.context.event.EventListener;

/** Receives this module's events, like the Doctor and Appointment modules will. */
public class ReceivedEvents {

    private final List<Object> events = new CopyOnWriteArrayList<>();

    @EventListener
    public void on(DoctorApprovedEvent event) {
        events.add(event);
    }

    @EventListener
    public void on(DoctorDeactivatedEvent event) {
        events.add(event);
    }

    public List<Object> all() {
        return List.copyOf(events);
    }

    public void clear() {
        events.clear();
    }
}
