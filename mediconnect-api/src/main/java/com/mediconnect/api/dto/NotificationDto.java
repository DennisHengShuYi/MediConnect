package com.mediconnect.api.dto;

import java.time.LocalDateTime;

/** UC3.7. */
public record NotificationDto(
        Long id,
        NotificationType type,
        String message,
        Long appointmentId,
        LocalDateTime createdAt,
        boolean read) {
}
