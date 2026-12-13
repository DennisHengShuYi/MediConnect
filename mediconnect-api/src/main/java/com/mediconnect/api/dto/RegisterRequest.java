package com.mediconnect.api.dto;

import java.time.LocalDate;

/** UC1.1. role is PATIENT or DOCTOR. Patients fill dateOfBirth and gender; doctors fill the last three fields. */
public record RegisterRequest(
        String name,
        String email,
        String password,
        String contactNumber,
        Role role,
        LocalDate dateOfBirth,
        Gender gender,
        String specialization,
        String qualification,
        String licenceNumber) {
}
