package com.mediconnect.api.dto;

import java.math.BigDecimal;
import java.util.Map;

/** UC5.5. totalRevenue counts paid bills only. */
public record RevenueSummaryDto(
        Map<AppointmentStatus, Long> appointmentsByStatus,
        long totalAppointments,
        BigDecimal totalRevenue) {
}
