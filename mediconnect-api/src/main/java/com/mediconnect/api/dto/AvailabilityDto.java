package com.mediconnect.api.dto;

/** UC3.1a. reason is null when available. */
public record AvailabilityDto(
        boolean available,
        String reason) {
}
