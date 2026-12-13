package com.mediconnect.api.dto;

/** UC4.1. */
public record AllergyRequest(
        String name,
        AllergySeverity severity) {
}
