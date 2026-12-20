package com.mediconnect.spring.doctor.fake;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.mediconnect.api.event.LeaveBlockedEvent;

import org.springframework.context.event.EventListener;

/** Receives this module's event, like the Appointment module will. */
public class ReceivedEvents {

    private final List<Object> events = new CopyOnWriteArrayList<>();

    @EventListener
    public void on(LeaveBlockedEvent event) {
        events.add(event);
    }

    public List<Object> all() {
        return List.copyOf(events);
    }

    public void clear() {
        events.clear();
    }
}
