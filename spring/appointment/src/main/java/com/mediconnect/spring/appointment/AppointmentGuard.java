package com.mediconnect.spring.appointment;

import jakarta.persistence.*;

/** One row serializes booking and appointment changes even across the two runtimes. */
@Entity
@Table(name="appointment_guard")
class AppointmentGuard {
    @Id Long id;
    protected AppointmentGuard() {}
}
