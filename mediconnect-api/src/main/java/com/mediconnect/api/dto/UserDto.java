package com.mediconnect.api.dto;

import java.time.LocalDate;

/** An account. Never contains the password. dateOfBirth and gender are null unless the role is PATIENT. */
public record UserDto(
        Long id,
        String name,
        String email,
        String contactNumber,
        String address,
        Role role,
        AccountStatus status,
        LocalDate dateOfBirth,
        Gender gender) {
}
