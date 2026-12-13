package com.mediconnect.api.event;

/** EventAdmin topics for the OSGi version. Spring Boot publishes the event object directly. */
public final class EventTopics {

    public static final String DOCTOR_APPROVED = "mediconnect/doctor/APPROVED";
    public static final String DOCTOR_DEACTIVATED = "mediconnect/doctor/DEACTIVATED";
    public static final String LEAVE_BLOCKED = "mediconnect/doctor/LEAVE_BLOCKED";
    public static final String APPOINTMENT_COMPLETED = "mediconnect/appointment/COMPLETED";

    /** The EventAdmin property that holds the event object. */
    public static final String PAYLOAD = "payload";

    private EventTopics() {
    }
}
