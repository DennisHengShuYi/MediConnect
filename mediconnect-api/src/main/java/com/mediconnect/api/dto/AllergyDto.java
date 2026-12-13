package com.mediconnect.api.dto;

/** A recorded allergy. */
public record AllergyDto(
        Long id,
        String name,
        AllergySeverity severity) {
}
